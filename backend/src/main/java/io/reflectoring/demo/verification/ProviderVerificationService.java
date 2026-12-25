package io.reflectoring.demo.verification;

import io.reflectoring.demo.audit.SecurityAuditService;
import io.reflectoring.demo.consent.PopiaConsentService;
import io.reflectoring.demo.provider.ProviderProfile;
import io.reflectoring.demo.provider.ProviderProfileRepository;
import io.reflectoring.demo.provider.ProviderTrade;
import io.reflectoring.demo.provider.ProviderTradeId;
import io.reflectoring.demo.provider.ProviderTradeRepository;
import io.reflectoring.demo.provider.Trade;
import io.reflectoring.demo.provider.TradeRisk;
import io.reflectoring.demo.user.AdminAuthority;
import io.reflectoring.demo.user.User;
import io.reflectoring.demo.verification.DocumentPreCheckService.PreCheckRequest;
import io.reflectoring.demo.verification.DocumentPreCheckService.PreCheckResult;
import io.reflectoring.demo.verification.VerificationDtos.AdminVerificationDetail;
import io.reflectoring.demo.verification.VerificationDtos.AdminVerificationItem;
import io.reflectoring.demo.verification.VerificationDtos.ApproveTradeRequest;
import io.reflectoring.demo.verification.VerificationDtos.LatestCheckView;
import io.reflectoring.demo.verification.VerificationDtos.PreCheckFlags;
import io.reflectoring.demo.verification.VerificationDtos.ProviderVerificationSummary;
import io.reflectoring.demo.verification.VerificationDtos.TradeVerificationView;
import io.reflectoring.demo.verification.VerificationDtos.VerificationDocumentView;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Per-trade credential verification for providers: the private vault, the
 * deterministic fraud checks and the admin decision workflow.
 *
 * <p>The pre-check seam is advisory only. Nothing here lets
 * {@link DocumentPreCheckService} change a trade's status: approval is always an
 * explicit admin action.</p>
 */
@Service
public class ProviderVerificationService {

    private static final int MAX_SUMMARY_LENGTH = 2000;

    private final ProviderProfileRepository profiles;
    private final ProviderTradeRepository trades;
    private final VerificationDocumentRepository documents;
    private final VerificationCheckRepository checks;
    private final VerificationVaultService vault;
    private final DocumentPreCheckService preCheck;
    private final DocumentPreCheckRunner preCheckRunner;
    private final boolean aiEnabled;
    private final PopiaConsentService consent;
    private final SecurityAuditService audit;

    /* Batch E9: best-effort transactional email (field-injected so existing
     * unit-test constructors keep compiling). */
    @Autowired(required = false)
    private io.reflectoring.demo.email.EmailDispatcher emails;

    public ProviderVerificationService(ProviderProfileRepository profiles,
                                       ProviderTradeRepository trades,
                                       VerificationDocumentRepository documents,
                                       VerificationCheckRepository checks,
                                       VerificationVaultService vault,
                                       DocumentPreCheckService preCheck,
                                       DocumentPreCheckRunner preCheckRunner,
                                       @Value("${fixr.verification.ai.enabled:false}") boolean aiEnabled,
                                       PopiaConsentService consent,
                                       SecurityAuditService audit) {
        this.profiles = profiles;
        this.trades = trades;
        this.documents = documents;
        this.checks = checks;
        this.vault = vault;
        this.preCheck = preCheck;
        this.preCheckRunner = preCheckRunner;
        this.aiEnabled = aiEnabled;
        this.consent = consent;
        this.audit = audit;
    }

    public record DocumentContent(byte[] data, String contentType, String filename) {
    }

    /* ------------------------------------------------------------------ */
    /* Provider side                                                       */
    /* ------------------------------------------------------------------ */

    @Transactional(readOnly = true)
    public ProviderVerificationSummary summary(User me) {
        ProviderProfile profile = requireProfile(me);
        return new ProviderVerificationSummary(
                profile.getId(),
                profile.getProviderTradeRows().stream()
                        .sorted(Comparator.comparing(ProviderTrade::isPrimary).reversed()
                                .thenComparing(row -> row.getTrade().ordinal()))
                        .map(this::tradeView)
                        .toList(),
                documents.findByProviderOrderByUploadedAtDescIdDesc(profile).stream()
                        .map(doc -> documentView(doc, profile, false))
                        .toList());
    }

    @Transactional
    public VerificationDocumentView upload(User me,
                                           MultipartFile file,
                                           VerificationDocType docType,
                                           Trade trade,
                                           String registrationNumber,
                                           LocalDate expiresAt) {
        ProviderProfile profile = requireProfile(me);
        if (docType == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a document type");
        }
        if (trade != null && !profile.offers(trade)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "You can only upload documents for one of your trades");
        }
        if (docType.isAccountWide() && trade != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "ID and proof of address are account-wide. Leave the trade empty.");
        }
        if (!docType.isAccountWide() && trade == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Choose the trade this document belongs to.");
        }

        /* POPIA: reject uploads without active consent for the current policy version. */
        consent.requireDocumentUploadConsent(me.getId());

        VerificationVaultService.StoredFile stored = vault.store(file);
        try {
            VerificationDocument document = new VerificationDocument();
            document.setProvider(profile);
            document.setTrade(trade);
            document.setDocType(docType);
            document.setStorageKey(stored.storageKey());
            document.setOriginalFilename(safeFilename(file.getOriginalFilename()));
            document.setContentType(stored.contentType());
            document.setSizeBytes(stored.sizeBytes());
            document.setSha256Hash(stored.sha256());
            document.setSubmittedRegNumber(normalizeRegistrationNumber(registrationNumber));
            document.setSubmittedExpiresAt(expiresAt);
            document = documents.save(document);

            if (trade != null) {
                ProviderTrade row = profile.tradeRow(trade)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                                "You do not work in that trade"));
                /* Re-upload on an already-VERIFIED trade must surface for re-review.
                 * It never auto-approves: the trade goes back to PENDING and an admin
                 * decides again. Audit history (existing documents and checks) is kept. */
                if (row.getVerificationStatus() == TradeVerificationStatus.UNVERIFIED
                        || row.getVerificationStatus() == TradeVerificationStatus.CHANGES_REQUESTED
                        || row.getVerificationStatus() == TradeVerificationStatus.REJECTED
                        || row.getVerificationStatus() == TradeVerificationStatus.VERIFIED) {
                    row.setVerificationStatus(TradeVerificationStatus.PENDING);
                    row.setReviewNote(null);
                    trades.save(row);
                }
            }

            recordPreCheck(document);
            audit.record("VERIFICATION_UPLOAD", me.getId(), me.getRole().name(),
                    "verification_document", document.getId(),
                    "doc_type=" + document.getDocType()
                            + " trade=" + (trade == null ? "account-wide" : trade));
            return documentView(document, profile, false);
        } catch (RuntimeException e) {
            /* The row rolled back, so the bytes must not be left behind. */
            vault.delete(stored.storageKey());
            throw e;
        }
    }

    @Transactional
    public void deleteOwnDocument(User me, Long id) {
        VerificationDocument document = findDocument(id);
        if (!document.getProvider().getUser().getId().equals(me.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only the provider who uploaded this document can delete it");
        }
        audit.record("VERIFICATION_DOCUMENT_DELETE", me.getId(), me.getRole().name(),
                "verification_document", id, null);
        purge(document);
    }

    @Transactional(readOnly = true)
    public DocumentContent content(User me, Long id) {
        VerificationDocument document = findDocument(id);
        boolean owner = document.getProvider().getUser().getId().equals(me.getId());
        boolean admin = AdminAuthority.isAdmin(me);
        if (!owner && !admin) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You cannot open this document");
        }
        if (document.getStatus() != VerificationDocStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "This document was purged");
        }
        audit.record("VERIFICATION_DOCUMENT_ACCESS", me.getId(), me.getRole().name(),
                "verification_document", id, null);
        return new DocumentContent(vault.load(document.getStorageKey()),
                document.getContentType(), document.getOriginalFilename());
    }

    /* ------------------------------------------------------------------ */
    /* Admin side                                                          */
    /* ------------------------------------------------------------------ */

    @Transactional(readOnly = true)
    public List<AdminVerificationItem> adminQueue(User admin, TradeVerificationStatus status) {
        requireAdmin(admin);
        List<ProviderTrade> rows = status == null
                ? trades.findAllWithProvider().stream()
                        .filter(row -> row.getVerificationStatus() != TradeVerificationStatus.UNVERIFIED)
                        .toList()
                : trades.findByStatusWithProvider(status);
        return rows.stream().map(this::adminItem).toList();
    }

    @Transactional(readOnly = true)
    public AdminVerificationDetail adminDetail(User admin, Long providerId, Trade trade) {
        requireAdmin(admin);
        ProviderTrade row = findTrade(providerId, trade);
        List<VerificationDocument> docs = relevantDocuments(row);
        List<VerificationDocumentView> views = docs.stream()
                .map(doc -> documentView(doc, row.getProvider(), true))
                .toList();
        /* The drawer's pre-check reflects THIS trade's active document only: a
         * purged account-wide GOV_ID check must never leak into a Plumber trade
         * banner, and PURGED rows are never presented as the active pre-check. */
        LatestCheckView latest = docs.stream()
                .filter(doc -> doc.getStatus() == VerificationDocStatus.ACTIVE
                        && row.getTrade() != null && row.getTrade().equals(doc.getTrade()))
                .flatMap(doc -> checks.findFirstByDocumentOrderByCreatedAtDescIdDesc(doc)
                        .stream()
                        .map(check -> checkView(check, doc, row.getProvider(), true)))
                .max(Comparator.comparing(LatestCheckView::createdAt))
                .orElse(null);
        String submittedRegNumber = docs.stream()
                .filter(doc -> doc.getStatus() == VerificationDocStatus.ACTIVE
                        && row.getTrade() != null && row.getTrade().equals(doc.getTrade()))
                .map(VerificationDocument::getSubmittedRegNumber)
                .filter(java.util.Objects::nonNull)
                .findFirst()
                .orElse(null);
        return new AdminVerificationDetail(
                row.getProvider().getId(),
                row.getProvider().getUser().getFullName(),
                row.getProvider().getUser().getEmail(),
                row.getProvider().getArea(),
                row.getTrade(),
                row.getVerificationStatus(),
                row.getRegNumberNormalized(),
                row.getLicenseExpiresAt(),
                row.getReviewNote(),
                row.getVerifiedAt(),
                row.getVerifiedBy() == null ? null : row.getVerifiedBy().getFullName(),
                warnings(row, docs),
                views,
                latest,
                submittedRegNumber,
                aiEnabled);
    }

    @Transactional
    public AdminVerificationDetail approve(User admin, Long providerId, Trade trade,
                                           ApproveTradeRequest request) {
        requireAdmin(admin);
        ProviderTrade row = findTrade(providerId, trade);

        String requestedReg = request == null ? null : normalizeRegistrationNumber(request.registrationNumber());
        String regNumber = requestedReg != null ? requestedReg : row.getRegNumberNormalized();
        LocalDate expiry = request != null && request.licenseExpiresAt() != null
                ? request.licenseExpiresAt()
                : row.getLicenseExpiresAt();
        String note = request == null ? null : trimToNull(request.note());

        if (note != null && note.length() > MAX_SUMMARY_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Keep the note under " + MAX_SUMMARY_LENGTH + " characters");
        }
        if (expiry != null && expiry.isBefore(LocalDate.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "That licence expiry date is in the past. Renew it before approving.");
        }
        if (regNumber != null
                && trades.existsVerifiedRegistrationForAnotherProvider(
                        trade, regNumber, TradeVerificationStatus.VERIFIED, providerId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "That registration number is already verified for " + trade
                            + " on another account.");
        }

        row.setVerificationStatus(TradeVerificationStatus.VERIFIED);
        row.setRegNumberNormalized(regNumber);
        row.setLicenseExpiresAt(expiry);
        row.setReviewNote(note);
        row.setVerifiedBy(admin);
        row.setVerifiedAt(Instant.now());
        try {
            trades.saveAndFlush(row);
        } catch (DataIntegrityViolationException e) {
            /* The partial unique index is the final guard for concurrent approvals. */
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "That registration number is already verified for " + trade
                            + " on another account.");
        }
        syncLegacyFlag(row.getProvider());
        audit.record("VERIFICATION_APPROVE", admin.getId(), admin.getRole().name(),
                "provider_trade", providerId, "trade=" + trade);
        emailVerificationDecision(row.getProvider(), outcomeLabel(TradeVerificationStatus.VERIFIED), trade);
        return adminDetail(admin, providerId, trade);
    }

    @Transactional
    public AdminVerificationDetail requestChanges(User admin, Long providerId, Trade trade,
                                                  String note) {
        return decideNegative(admin, providerId, trade, note, TradeVerificationStatus.CHANGES_REQUESTED);
    }

    @Transactional
    public AdminVerificationDetail reject(User admin, Long providerId, Trade trade, String note) {
        return decideNegative(admin, providerId, trade, note, TradeVerificationStatus.REJECTED);
    }

    @Transactional
    public VerificationDocumentView purgeDocument(User admin, Long documentId) {
        requireAdmin(admin);
        VerificationDocument document = findDocument(documentId);
        audit.record("VERIFICATION_DOCUMENT_PURGE", admin.getId(), admin.getRole().name(),
                "verification_document", documentId, null);
        purge(document);
        return documentView(document, document.getProvider(), true);
    }

    /**
     * Admin-triggered re-run. It only ever inserts a QUEUED verification_checks
     * row; approval stays a separate, explicit decision.
     */
    @Transactional
    public LatestCheckView queuePreCheck(User admin, Long documentId) {
        requireAdmin(admin);
        VerificationDocument document = findDocument(documentId);
        if (document.getStatus() != VerificationDocStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This document was purged, so it cannot be pre-checked.");
        }
        if (!aiEnabled) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Automated pre-check is off. Set VERIFICATION_AI_ENABLED=true and GEMINI_API_KEY "
                            + "on the backend, then restart it.");
        }
        VerificationCheck check = newQueuedCheck(document);
        checks.save(check);
        runAfterCommit(check.getId());
        return checkView(check, document, document.getProvider(), true);
    }

    /* ------------------------------------------------------------------ */
    /* Helpers                                                             */
    /* ------------------------------------------------------------------ */

    private AdminVerificationDetail decideNegative(User admin, Long providerId, Trade trade,
                                                   String note, TradeVerificationStatus status) {
        requireAdmin(admin);
        String trimmed = trimToNull(note);
        if (trimmed == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Add a note so the provider knows what to fix");
        }
        if (trimmed.length() > MAX_SUMMARY_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Keep the note under " + MAX_SUMMARY_LENGTH + " characters");
        }
        ProviderTrade row = findTrade(providerId, trade);
        row.setVerificationStatus(status);
        row.setReviewNote(trimmed);
        row.setVerifiedBy(admin);
        row.setVerifiedAt(Instant.now());
        trades.save(row);
        syncLegacyFlag(row.getProvider());
        audit.record("VERIFICATION_DECLINE", admin.getId(), admin.getRole().name(),
                "provider_trade", providerId, "trade=" + trade + " status=" + status);
        emailVerificationDecision(row.getProvider(), outcomeLabel(status), trade);
        return adminDetail(admin, providerId, trade);
    }

    /*
     * Best-effort verification decision email: the outcome word and trade only.
     * Never attaches or quotes ID documents, registration numbers, notes or
     * any other sensitive content (privacy invariant).
     */
    private void emailVerificationDecision(ProviderProfile profile, String outcome, Trade trade) {
        if (emails == null || profile == null || profile.getUser() == null
                || profile.getUser().getEmail() == null) {
            return;
        }
        try {
            emails.verificationDecision(profile.getUser().getEmail(),
                    profile.getUser().getFullName(),
                    trade == null ? "" : trade.name().toLowerCase(java.util.Locale.ROOT),
                    outcome);
        } catch (RuntimeException e) {
            /* Email must never affect the verification decision transaction. */
        }
    }

    private static String outcomeLabel(TradeVerificationStatus status) {
        return switch (status) {
            case VERIFIED -> "Approved";
            case REJECTED -> "Rejected";
            case CHANGES_REQUESTED -> "Changes requested";
            default -> "Updated";
        };
    }

    private void syncLegacyFlag(ProviderProfile profile) {
        profile.syncLegacyVerifiedFlag();
        profiles.save(profile);
    }

    private ProviderProfile requireProfile(User me) {
        return profiles.findByUser(me)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Create your provider profile first"));
    }

    private void requireAdmin(User me) {
        AdminAuthority.requireAdmin(me);
    }

    private ProviderTrade findTrade(Long providerId, Trade trade) {
        if (trade == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a trade");
        }
        return trades.findById(new ProviderTradeId(providerId, trade))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "No verification record for that provider and trade"));
    }

    private VerificationDocument findDocument(Long id) {
        return documents.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Document not found"));
    }

    private void purge(VerificationDocument document) {
        if (document.getStatus() == VerificationDocStatus.PURGED) {
            return;
        }
        vault.delete(document.getStorageKey());
        document.setStatus(VerificationDocStatus.PURGED);
        document.setPurgedAt(Instant.now());
        documents.save(document);
    }

    /*
     * Uploads never wait on the AI. With AI enabled this inserts a QUEUED row
     * and schedules the worker only after the transaction commits, so the
     * worker always sees the saved document. With AI disabled the NoOp seam
     * records a SKIPPED row immediately.
     */
    private void recordPreCheck(VerificationDocument document) {
        if (!aiEnabled) {
            PreCheckResult result = preCheck.preCheck(new PreCheckRequest(
                    document.getDocType(),
                    document.getTrade(),
                    document.getContentType(),
                    null,
                    displayName(document)));
            VerificationCheck check = new VerificationCheck();
            check.setDocument(document);
            check.setEngineName(preCheck.engineName());
            check.setStatus(VerificationCheckStatus.SKIPPED);
            check.setSummaryForAdmin(result == null
                    ? "Automated pre-check disabled - manual review."
                    : result.summaryForAdmin());
            checks.save(check);
            return;
        }
        VerificationCheck check = newQueuedCheck(document);
        checks.save(check);
        runAfterCommit(check.getId());
    }

    private VerificationCheck newQueuedCheck(VerificationDocument document) {
        VerificationCheck check = new VerificationCheck();
        check.setDocument(document);
        check.setEngineName(preCheck.engineName());
        check.setStatus(VerificationCheckStatus.QUEUED);
        return check;
    }

    /* The async worker must run after commit, never inside the upload tx. */
    private void runAfterCommit(Long checkId) {
        Runnable task = () -> preCheckRunner.runAsync(checkId);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    task.run();
                }
            });
        } else {
            task.run();
        }
    }

    private static String displayName(VerificationDocument document) {
        return document.getProvider() == null || document.getProvider().getUser() == null
                ? null
                : document.getProvider().getUser().getFullName();
    }

    private TradeVerificationView tradeView(ProviderTrade row) {
        return new TradeVerificationView(
                row.getTrade(),
                row.isPrimary(),
                row.getVerificationStatus(),
                row.getRegNumberNormalized(),
                row.getLicenseExpiresAt(),
                row.getReviewNote(),
                row.getVerifiedAt(),
                row.getVerifiedBy() == null ? null : row.getVerifiedBy().getFullName(),
                TradeRisk.isHighRisk(row.getTrade()),
                row.isExpired());
    }

    private VerificationDocumentView documentView(VerificationDocument document,
                                                  ProviderProfile profile,
                                                  boolean includeCheckDetail) {
        boolean duplicateHash = documents.existsHashOnAnotherProvider(
                document.getSha256Hash(), profile.getId());
        boolean duplicateRegistration = document.getSubmittedRegNumber() != null
                && document.getTrade() != null
                && trades.existsVerifiedRegistrationForAnotherProvider(
                        document.getTrade(), document.getSubmittedRegNumber(),
                        TradeVerificationStatus.VERIFIED, profile.getId());
        boolean expired = document.getSubmittedExpiresAt() != null
                && document.getSubmittedExpiresAt().isBefore(LocalDate.now());
        LatestCheckView latestCheck = checks.findFirstByDocumentOrderByCreatedAtDescIdDesc(document)
                .map(check -> checkView(check, document, profile, includeCheckDetail))
                .orElse(null);
        String hash = document.getSha256Hash();
        return new VerificationDocumentView(
                document.getId(),
                document.getDocType(),
                document.getTrade(),
                document.getOriginalFilename(),
                document.getContentType(),
                document.getSizeBytes(),
                document.getUploadedAt(),
                document.getStatus(),
                document.getPurgedAt(),
                hash == null ? null : hash.substring(0, Math.min(12, hash.length())),
                duplicateHash,
                duplicateRegistration,
                expired,
                document.getStatus() == VerificationDocStatus.ACTIVE
                        ? "/api/verification/documents/" + document.getId() + "/content"
                        : null,
                latestCheck);
    }

    /*
     * Admins get the full AI triage. Providers only get the outcome word: the
     * summary, extracted fields and red flags are internal review material.
     */
    private LatestCheckView checkView(VerificationCheck check,
                                      VerificationDocument document,
                                      ProviderProfile profile,
                                      boolean includeCheckDetail) {
        if (!includeCheckDetail) {
            return new LatestCheckView(
                    check.getId(),
                    document.getId(),
                    check.getEngineName(),
                    check.getStatus().name(),
                    null, null, null, null, null, null, null, null, null, null, null, null,
                    check.getCreatedAt(),
                    null);
        }

        String normalizedReg = normalizeRegistrationNumber(check.getRegistrationNumber());
        boolean duplicateRegistration = document.getTrade() != null
                && normalizedReg != null
                && trades.existsVerifiedRegistrationForAnotherProvider(
                        document.getTrade(), normalizedReg,
                        TradeVerificationStatus.VERIFIED, profile.getId());
        PreCheckCrossChecks.Result flags = PreCheckCrossChecks.evaluate(
                check.getExtractedName(),
                check.getExpiryDate(),
                check.getMatchesRequestedTrade(),
                check.getDocTypeDetected(),
                document.getDocType(),
                document.getTrade(),
                profile.getUser().getFullName(),
                duplicateRegistration,
                LocalDate.now());
        return new LatestCheckView(
                check.getId(),
                document.getId(),
                check.getEngineName(),
                check.getStatus().name(),
                check.getDocTypeDetected(),
                check.getMatchesRequestedTrade(),
                check.getExtractedName(),
                check.getRegistrationNumber(),
                check.getIssuer(),
                check.getExpiryDate(),
                check.getIsReadable(),
                check.getTamperingRedFlags(),
                check.getConfidence(),
                check.getSummaryForAdmin(),
                check.getModelVersion(),
                check.getPromptVersion(),
                check.getCreatedAt(),
                new PreCheckFlags(flags.nameMismatch(), flags.expired(), flags.tradeMismatch(),
                        flags.duplicateRegistration(), flags.messages()));
    }

    private AdminVerificationItem adminItem(ProviderTrade row) {
        ProviderProfile provider = row.getProvider();
        List<VerificationDocument> docs = relevantDocuments(row);
        boolean duplicateHash = docs.stream().anyMatch(doc ->
                documents.existsHashOnAnotherProvider(doc.getSha256Hash(), provider.getId()));
        boolean expiredDocument = row.isExpired() || docs.stream().anyMatch(doc ->
                doc.getSubmittedExpiresAt() != null
                        && doc.getSubmittedExpiresAt().isBefore(LocalDate.now()));
        Instant latestUpload = docs.stream()
                .map(VerificationDocument::getUploadedAt)
                .max(Comparator.naturalOrder())
                .orElse(null);
        return new AdminVerificationItem(
                provider.getId(),
                provider.getUser().getFullName(),
                provider.getUser().getEmail(),
                provider.getArea(),
                row.getTrade(),
                row.getVerificationStatus(),
                row.getRegNumberNormalized(),
                row.getLicenseExpiresAt(),
                row.getReviewNote(),
                row.getVerifiedAt(),
                row.getVerifiedBy() == null ? null : row.getVerifiedBy().getFullName(),
                (int) docs.stream()
                        .filter(doc -> doc.getStatus() == VerificationDocStatus.ACTIVE)
                        .count(),
                (int) docs.size(),
                duplicateHash,
                expiredDocument,
                latestUpload);
    }

    /* Trade-specific documents plus account-wide ones (ID, proof of address). */
    private List<VerificationDocument> relevantDocuments(ProviderTrade row) {
        ProviderProfile provider = row.getProvider();
        return documents.findByProviderOrderByUploadedAtDescIdDesc(provider).stream()
                .filter(doc -> doc.getTrade() == null || doc.getTrade() == row.getTrade())
                .toList();
    }

    private List<String> warnings(ProviderTrade row, List<VerificationDocument> docs) {
        List<String> warnings = new ArrayList<>();
        Long providerId = row.getProvider().getId();

        if (docs.stream().anyMatch(doc ->
                documents.existsHashOnAnotherProvider(doc.getSha256Hash(), providerId))) {
            warnings.add("A document with the same file hash was uploaded on another provider's account.");
        }

        Set<String> regNumbers = new LinkedHashSet<>();
        if (row.getRegNumberNormalized() != null) {
            regNumbers.add(row.getRegNumberNormalized());
        }
        docs.stream()
                .map(VerificationDocument::getSubmittedRegNumber)
                .filter(java.util.Objects::nonNull)
                .forEach(regNumbers::add);
        for (String regNumber : regNumbers) {
            if (trades.existsVerifiedRegistrationForAnotherProvider(
                    row.getTrade(), regNumber, TradeVerificationStatus.VERIFIED, providerId)) {
                warnings.add("Registration number " + regNumber + " is already verified for "
                        + row.getTrade() + " on another account.");
            }
        }

        docs.stream()
                .map(VerificationDocument::getSubmittedExpiresAt)
                .filter(java.util.Objects::nonNull)
                .filter(date -> date.isBefore(LocalDate.now()))
                .findFirst()
                .ifPresent(date -> warnings.add(
                        "A submitted document expired on " + date + "."));
        if (row.isExpired()) {
            warnings.add("The licence expiry date on record (" + row.getLicenseExpiresAt() + ") has passed.");
        }
        return warnings;
    }

    /** Normalizes a registration number so duplicates compare reliably. */
    static String normalizeRegistrationNumber(String value) {
        if (value == null) return null;
        String normalized = value.trim().toUpperCase(Locale.ROOT)
                .replaceAll("[^A-Z0-9-]", "");
        return normalized.isEmpty() ? null : normalized;
    }

    private static String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /* Keeps only the base name: no directories, no control characters. */
    private static String safeFilename(String original) {
        if (original == null || original.isBlank()) return "document";
        String name = original.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);
        name = name.replaceAll("[\\p{Cntrl}]", "").trim();
        if (name.isEmpty()) return "document";
        return name.length() > 255 ? name.substring(0, 255) : name;
    }
}
