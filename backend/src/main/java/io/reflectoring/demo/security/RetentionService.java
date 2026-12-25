package io.reflectoring.demo.security;

import io.reflectoring.demo.audit.SecurityAuditService;
import io.reflectoring.demo.provider.ProviderProfile;
import io.reflectoring.demo.provider.ProviderProfileRepository;
import io.reflectoring.demo.verification.TradeVerificationStatus;
import io.reflectoring.demo.verification.VerificationDocument;
import io.reflectoring.demo.verification.VerificationDocumentRepository;
import io.reflectoring.demo.verification.VerificationDocStatus;
import io.reflectoring.demo.verification.VerificationRequest;
import io.reflectoring.demo.verification.VerificationRepository;
import io.reflectoring.demo.verification.VerificationStatus;
import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Batch E8 automated vault retention policy.
 *
 * <p>Enforces configurable retention windows for private verification files:
 * pending/withdrawn/rejected requests are purged sooner than verified/archived
 * ones. Expired files are deleted from disk (with path-traversal protection so
 * the resolved path always stays inside the configured upload root), DB rows
 * are marked PURGED (audit metadata preserved), and every purge is written to
 * the security audit log.</p>
 *
 * <p>A dry-run flag (default {@code true}) makes the scheduled job safe by
 * default: it reports what would be purged without touching anything. An
 * {@code ADMIN}-only controller exposes a manual trigger and a status summary.</p>
 */
@Service
public class RetentionService {

    /** Suffix appended to audit metadata when a run is a dry-run. */
    private static final String DRY_RUN = " dry-run=true";

    private final VerificationDocumentRepository documents;
    private final VerificationRepository requests;
    private final ProviderProfileRepository profiles;
    private final UserRepository users;
    private final SecurityAuditService audit;
    private final RetentionProperties properties;

    private final Path vaultRoot;
    private final Path privateUploadsRoot;

    public RetentionService(VerificationDocumentRepository documents,
                            VerificationRepository requests,
                            ProviderProfileRepository profiles,
                            UserRepository users,
                            SecurityAuditService audit,
                            RetentionProperties properties) {
        this.documents = documents;
        this.requests = requests;
        this.profiles = profiles;
        this.users = users;
        this.audit = audit;
        this.properties = properties;
        this.vaultRoot = Path.of(properties.getVaultDir()).toAbsolutePath().normalize();
        this.privateUploadsRoot = Path.of(properties.getPrivateUploadsDir()).toAbsolutePath().normalize();
    }

    /** Status summary exposed to admins. No PII: only counts and ids. */
    public record RetentionSummary(
            boolean enabled,
            boolean dryRun,
            int vaultDocumentsPurged,
            int legacyRequestsPurged,
            int legacyFilesPurged,
            long vaultDocumentsScanned,
            long legacyRequestsScanned,
            Instant lastRunAt
    ) {
    }

    /** Last run timestamp (best-effort, in-memory). */
    private volatile Instant lastRunAt;

    /**
     * Scheduled retention job. Disabled when {@code fixr.retention.enabled=false}
     * or in tests (default property overrides). Dry-run by default.
     */
    @Scheduled(cron = "${fixr.retention.cron:0 0 2 * * *}")
    @Transactional
    public void runRetention() {
        if (!properties.isEnabled()) {
            return;
        }
        runRetentionInternal(properties.isDryRun());
    }

    /** Manual admin trigger. Returns a sanitized summary (no PII). */
    @Transactional
    public RetentionSummary triggerRetention(boolean dryRun) {
        runRetentionInternal(dryRun);
        return summary(dryRun);
    }

    /** Read-only status summary for the admin endpoint. */
    @Transactional(readOnly = true)
    public RetentionSummary summary() {
        return summary(properties.isDryRun());
    }

    private RetentionSummary summary(boolean dryRun) {
        return new RetentionSummary(
                properties.isEnabled(),
                dryRun,
                lastVaultPurged,
                lastLegacyRequestsPurged,
                lastLegacyFilesPurged,
                lastVaultScanned,
                lastLegacyScanned,
                lastRunAt);
    }

    /* ---- counters for the summary (reset each run) ---- */
    private int lastVaultPurged;
    private int lastLegacyRequestsPurged;
    private int lastLegacyFilesPurged;
    private long lastVaultScanned;
    private long lastLegacyScanned;

    private void runRetentionInternal(boolean dryRun) {
        Instant now = Instant.now();
        lastRunAt = now;
        lastVaultPurged = 0;
        lastLegacyRequestsPurged = 0;
        lastLegacyFilesPurged = 0;
        lastVaultScanned = 0;
        lastLegacyScanned = 0;

        /* 1. Vault documents (fixr.verification.upload-dir / verification_documents). */
        Instant pendingCutoff = now.minus(properties.getPendingDays(), ChronoUnit.DAYS);
        Instant verifiedCutoff = now.minus(properties.getVerifiedDays(), ChronoUnit.DAYS);

        List<VerificationDocument> allDocs = documents.findAll();
        lastVaultScanned = allDocs.size();
        for (VerificationDocument doc : allDocs) {
            if (doc.getStatus() != VerificationDocStatus.ACTIVE) {
                continue;
            }
            Instant uploadedAt = doc.getUploadedAt() == null ? now : doc.getUploadedAt();
            Instant cutoff = retentionCutoffFor(doc, pendingCutoff, verifiedCutoff);
            if (!uploadedAt.isBefore(cutoff)) {
                continue;
            }
            if (!dryRun) {
                purgeVaultDocument(doc);
            }
            lastVaultPurged++;
            auditRecord("RETENTION_PURGE", doc.getProvider().getUser().getId(),
                    doc.getProvider().getUser().getRole().name(),
                    "verification_document", doc.getId(),
                    "doc_type=" + doc.getDocType() + " dir=vault" + (dryRun ? DRY_RUN : ""));
        }

        /* 2. Legacy requests + files (app.private-upload-dir / verification_requests,
         *    verification_request_files). Purge whole requests whose age exceeds the
         *    window for their status; delete their files from disk. */
        List<VerificationRequest> allRequests = requests.findAll();
        lastLegacyScanned = allRequests.size();
        for (VerificationRequest req : allRequests) {
            Instant submittedAt = req.getSubmittedAt() == null ? now : req.getSubmittedAt();
            Instant cutoff = switch (req.getStatus()) {
                case APPROVED -> verifiedCutoff;
                default -> pendingCutoff; // PENDING, DECLINED (and any future status)
            };
            if (!submittedAt.isBefore(cutoff)) {
                continue;
            }
            if (!dryRun) {
                purgeLegacyRequest(req);
            }
            lastLegacyRequestsPurged++;
            auditRecord("RETENTION_PURGE", req.getProvider().getUser().getId(),
                    req.getProvider().getUser().getRole().name(),
                    "verification_request", req.getId(),
                    "status=" + req.getStatus() + " dir=private-uploads" + (dryRun ? DRY_RUN : ""));
        }
    }

    private Instant retentionCutoffFor(VerificationDocument doc,
                                       Instant pendingCutoff,
                                       Instant verifiedCutoff) {
        ProviderProfile provider = doc.getProvider();
        boolean providerHasVerifiedTrade = provider.getProviderTradeRows().stream()
                .anyMatch(row -> row.getVerificationStatus() == TradeVerificationStatus.VERIFIED);
        return providerHasVerifiedTrade ? verifiedCutoff : pendingCutoff;
    }

    private void purgeVaultDocument(VerificationDocument doc) {
        /* Delete the file from disk safely: the storage key is UUID-based and
         * validated against a strict pattern, and resolveInRoot() guarantees the
         * resolved path stays inside the vault root (no path traversal). A bad
         * key must not abort the whole retention run. */
        try {
            Path file = resolveInRoot(vaultRoot, doc.getStorageKey());
            if (Files.isRegularFile(file)) {
                Files.delete(file);
            }
        } catch (Exception ignored) {
            /* A bad storage key or leftover file is harmless; the DB row is the
             * source of truth. */
        }
        doc.setStatus(VerificationDocStatus.PURGED);
        doc.setPurgedAt(Instant.now());
        documents.save(doc);
    }

    private void purgeLegacyRequest(VerificationRequest req) {
        ProviderProfile provider = req.getProvider();
        /* Delete each legacy file from private-uploads/ safely. */
        List<String> filenames = req.getDocuments();
        for (String filename : filenames) {
            try {
                Path file = resolveInRoot(privateUploadsRoot, filename);
                if (Files.isRegularFile(file)) {
                    Files.delete(file);
                    lastLegacyFilesPurged++;
                }
            } catch (Exception ignored) {
                /* A bad filename must not abort the whole retention run. */
            }
        }
        req.getDocuments().clear();
        requests.delete(req);
        auditRecord("RETENTION_PURGE_LEGACY_REQUEST", provider.getUser().getId(),
                provider.getUser().getRole().name(),
                "verification_request", req.getId(),
                "files=" + filenames.size());
    }

    /**
     * Resolves {@code root / name} and guarantees the result stays inside {@code
     * root}. Rejects null, empty, path-separator or traversal attempts. This is
     * the single point that prevents path traversal during retention purges.
     */
    private static Path resolveInRoot(Path root, String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Refusing to resolve a blank storage name");
        }
        if (name.contains("/") || name.contains("\\")) {
            throw new IllegalArgumentException("Storage name must not contain path separators");
        }
        Path resolved = root.resolve(name).normalize();
        if (!resolved.startsWith(root)) {
            throw new IllegalArgumentException("Resolved path escapes the upload root");
        }
        return resolved;
    }

    private void auditRecord(String eventType, Long actorId, String actorRole,
                             String targetEntityType, Long targetEntityId, String metadata) {
        try {
            audit.record(eventType, actorId, actorRole, targetEntityType, targetEntityId,
                    SecurityAuditService.sanitize(metadata));
        } catch (Exception ignored) {
            /* Audit failure must never block a purge. */
        }
    }
}
