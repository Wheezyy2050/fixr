package io.reflectoring.demo.verification;

import io.reflectoring.demo.provider.Trade;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/* Shared data transfer objects for per-trade provider verification. */
final class VerificationDtos {

    private VerificationDtos() {
    }

    record TradeVerificationView(
            Trade trade,
            boolean primary,
            TradeVerificationStatus status,
            String registrationNumber,
            LocalDate licenseExpiresAt,
            String reviewNote,
            Instant verifiedAt,
            String verifiedByName,
            boolean highRisk,
            boolean expired) {
    }

    /* Deterministic Java cross-checks; never the model's own verdict. */
    record PreCheckFlags(
            boolean nameMismatch,
            boolean expired,
            boolean tradeMismatch,
            boolean duplicateRegistration,
            List<String> messages) {
    }

    record LatestCheckView(
            Long id,
            Long documentId,
            String engineName,
            String status,
            String docTypeDetected,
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
            String promptVersion,
            Instant createdAt,
            PreCheckFlags flags) {
    }

    record VerificationDocumentView(
            Long id,
            VerificationDocType docType,
            Trade trade,
            String originalFilename,
            String contentType,
            long sizeBytes,
            Instant uploadedAt,
            VerificationDocStatus status,
            Instant purgedAt,
            String sha256Prefix,
            boolean duplicateHash,
            boolean duplicateRegistration,
            boolean expired,
            String contentUrl,
            LatestCheckView latestCheck) {
    }

    record ProviderVerificationSummary(
            Long providerId,
            List<TradeVerificationView> trades,
            List<VerificationDocumentView> documents) {
    }

    record AdminVerificationItem(
            Long providerId,
            String providerName,
            String providerEmail,
            String area,
            Trade trade,
            TradeVerificationStatus status,
            String registrationNumber,
            LocalDate licenseExpiresAt,
            String reviewNote,
            Instant verifiedAt,
            String verifiedByName,
            int activeDocuments,
            int totalDocuments,
            boolean duplicateHash,
            boolean expiredDocument,
            Instant latestUploadAt) {
    }

    record AdminVerificationDetail(
            Long providerId,
            String providerName,
            String providerEmail,
            String area,
            Trade trade,
            TradeVerificationStatus status,
            String registrationNumber,
            LocalDate licenseExpiresAt,
            String reviewNote,
            Instant verifiedAt,
            String verifiedByName,
            List<String> warnings,
            List<VerificationDocumentView> documents,
            LatestCheckView latestCheck,
            String submittedRegNumber,
            boolean aiEnabled) {
    }

    record ApproveTradeRequest(String registrationNumber, LocalDate licenseExpiresAt, String note) {
    }

    record ReviewNoteRequest(@NotBlank @Size(max = 2000) String note) {
    }
}
