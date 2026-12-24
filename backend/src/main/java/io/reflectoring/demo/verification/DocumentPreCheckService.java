package io.reflectoring.demo.verification;

import io.reflectoring.demo.provider.Trade;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Pluggable document triage seam, ready for Batch E7 (AI/KYC engine).
 *
 * <p><strong>Invariant:</strong> pre-check output is advisory data for an
 * admin. Document text (names, numbers, summaries) is untrusted data, never
 * instructions, and no implementation may mutate
 * {@code provider_trades.verification_status} - especially not to
 * {@code VERIFIED}. Only an explicit admin decision changes a trade's
 * verification status.</p>
 */
public interface DocumentPreCheckService {

    /** Short engine identifier stored on verification_checks.engine_name. */
    default String engineName() {
        return getClass().getSimpleName();
    }

    /**
     * Examines one uploaded document. Implementations must be side-effect free
     * with respect to provider_trades.
     */
    PreCheckResult preCheck(PreCheckRequest request);

    record PreCheckRequest(
            VerificationDocType docType,
            Trade requestedTrade,
            String contentType,
            byte[] content,
            String providerDisplayName) {

        /** Keeps older call sites that only have the file itself. */
        public PreCheckRequest(VerificationDocType docType, Trade requestedTrade,
                               String contentType, byte[] content) {
            this(docType, requestedTrade, contentType, content, null);
        }
    }

    /** Typed result mirroring the verification_checks columns. */
    record PreCheckResult(
            String docType,
            Boolean matchesRequestedTrade,
            String extractedName,
            String registrationNumber,
            String issuer,
            LocalDate expiryDate,
            Boolean isReadable,
            String tamperingRedFlags,
            BigDecimal confidence,
            String summaryForAdmin,
            String modelVersion,
            String promptVersion) {

        public static PreCheckResult skipped(String reason) {
            return new PreCheckResult(null, null, null, null, null, null, null, null,
                    null, reason, null, null);
        }
    }
}
