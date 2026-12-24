package io.reflectoring.demo.verification;

import io.reflectoring.demo.config.AsyncConfig;
import io.reflectoring.demo.provider.Trade;
import io.reflectoring.demo.verification.DocumentPreCheckService.PreCheckRequest;
import io.reflectoring.demo.verification.DocumentPreCheckService.PreCheckResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Runs one queued pre-check off the request thread.
 *
 * <p>Deliberately depends on no provider_trades repository: the only row it
 * can write is verification_checks. The short read/write transactions never
 * wrap the slow HTTP call, so a Gemini timeout cannot hold a database
 * connection.</p>
 */
@Service
public class DocumentPreCheckRunner {

    private static final Logger log = LoggerFactory.getLogger(DocumentPreCheckRunner.class);

    static final String GENERIC_FAILURE = "Automated pre-check failed - manual review.";

    private final VerificationCheckRepository checks;
    private final VerificationVaultService vault;
    private final DocumentPreCheckService preCheck;
    private final TransactionTemplate transactionTemplate;

    public DocumentPreCheckRunner(VerificationCheckRepository checks,
                                  VerificationVaultService vault,
                                  DocumentPreCheckService preCheck,
                                  PlatformTransactionManager transactionManager) {
        this.checks = checks;
        this.vault = vault;
        this.preCheck = preCheck;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    private record WorkItem(Long checkId,
                            VerificationDocType docType,
                            Trade trade,
                            String contentType,
                            String storageKey,
                            String providerDisplayName,
                            boolean purged) {
    }

    @Async(AsyncConfig.VERIFICATION_PRECHECK_EXECUTOR)
    public void runAsync(Long checkId) {
        try {
            WorkItem item = transactionTemplate.execute(status -> loadWork(checkId));
            if (item == null) {
                return;
            }

            PreCheckResult result = null;
            String failure = null;
            if (item.purged()) {
                failure = null;
            } else {
                try {
                    byte[] content = vault.load(item.storageKey());
                    result = preCheck.preCheck(new PreCheckRequest(item.docType(), item.trade(),
                            item.contentType(), content, item.providerDisplayName()));
                } catch (PreCheckException e) {
                    failure = safeFailure(e.getMessage());
                } catch (RuntimeException e) {
                    failure = GENERIC_FAILURE;
                    log.warn("Pre-check {} failed: {}", checkId, e.getClass().getSimpleName());
                }
            }

            final PreCheckResult finalResult = result;
            final String finalFailure = failure;
            transactionTemplate.executeWithoutResult(status -> saveOutcome(checkId, finalResult, finalFailure));
        } catch (RuntimeException e) {
            /* Never log document content, request bodies or keys. */
            log.warn("Pre-check {} could not be completed: {}", checkId, e.getClass().getSimpleName());
        }
    }

    private WorkItem loadWork(Long checkId) {
        VerificationCheck check = checks.findById(checkId).orElse(null);
        if (check == null || check.getStatus() != VerificationCheckStatus.QUEUED) {
            return null;
        }
        VerificationDocument document = check.getDocument();
        boolean purged = document.getStatus() != VerificationDocStatus.ACTIVE;
        return new WorkItem(check.getId(), document.getDocType(), document.getTrade(),
                document.getContentType(), document.getStorageKey(),
                document.getProvider().getUser().getFullName(), purged);
    }

    private void saveOutcome(Long checkId, PreCheckResult result, String failure) {
        VerificationCheck check = checks.findById(checkId).orElse(null);
        if (check == null || check.getStatus() != VerificationCheckStatus.QUEUED) {
            return;
        }
        if (check.getDocument().getStatus() != VerificationDocStatus.ACTIVE) {
            markSkipped(check, "The document was purged before the pre-check ran.");
        } else {
            applyOutcome(check, result, failure);
        }
        checks.save(check);
    }

    /**
     * Deterministic mapping from an engine outcome to the check row. Never
     * touches a trade: there is no verification-status field here at all.
     */
    static void applyOutcome(VerificationCheck check, PreCheckResult result, String failure) {
        if (failure != null || result == null) {
            check.setStatus(VerificationCheckStatus.FAILED);
            check.setSummaryForAdmin(safeFailure(failure));
            return;
        }
        check.setStatus(VerificationCheckStatus.ANALYZED);
        check.setDocTypeDetected(result.docType());
        check.setMatchesRequestedTrade(result.matchesRequestedTrade());
        check.setExtractedName(result.extractedName());
        check.setRegistrationNumber(result.registrationNumber());
        check.setIssuer(result.issuer());
        check.setExpiryDate(result.expiryDate());
        check.setIsReadable(result.isReadable());
        check.setTamperingRedFlags(result.tamperingRedFlags());
        check.setConfidence(result.confidence());
        check.setSummaryForAdmin(result.summaryForAdmin());
        check.setModelVersion(result.modelVersion());
        check.setPromptVersion(result.promptVersion());
    }

    static void markSkipped(VerificationCheck check, String reason) {
        check.setStatus(VerificationCheckStatus.SKIPPED);
        check.setSummaryForAdmin(safeFailure(reason));
    }

    private static String safeFailure(String message) {
        String cleaned = GeminiDocumentPreCheckService.oneLine(message, 300);
        return cleaned == null ? GENERIC_FAILURE : cleaned;
    }
}
