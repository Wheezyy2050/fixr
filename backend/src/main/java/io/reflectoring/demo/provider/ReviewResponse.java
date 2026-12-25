package io.reflectoring.demo.provider;

import java.time.Instant;

/**
 * One rendered customer review. {@code verifiedBooking} is true only when the
 * review is tied to a booking whose job is COMPLETED — the sole way any new
 * review can enter the system (server-enforced), so it backs the subtle
 * "Verified booking" label on rendered reviews. Legacy rating rows written
 * before Batch E9 have no booking link and stay false.
 */
public record ReviewResponse(
        Long id,
        int rating,
        String comment,
        String customerName,
        Instant createdAt,
        boolean verifiedBooking) {
}
