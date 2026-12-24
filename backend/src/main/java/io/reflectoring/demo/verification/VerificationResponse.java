package io.reflectoring.demo.verification;

import io.reflectoring.demo.provider.Trade;

import java.time.Instant;
import java.util.List;

public record VerificationResponse(
        Long id,
        Long providerId,
        String providerName,
        Trade trade,
        String area,
        VerificationStatus status,
        String reviewerNote,
        Instant submittedAt,
        Instant reviewedAt,
        List<String> documents) {

    /** Providers see the status and the reviewer's note, never the file names. */
    static VerificationResponse forProvider(VerificationRequest r) {
        return of(r, List.of());
    }

    static VerificationResponse forAdmin(VerificationRequest r) {
        return of(r, List.copyOf(r.getDocuments()));
    }

    private static VerificationResponse of(VerificationRequest r, List<String> documents) {
        return new VerificationResponse(
                r.getId(),
                r.getProvider().getId(),
                r.getProvider().getUser().getFullName(),
                r.getProvider().getTrade(),
                r.getProvider().getArea(),
                r.getStatus(),
                r.getReviewerNote(),
                r.getSubmittedAt(),
                r.getReviewedAt(),
                documents);
    }
}
