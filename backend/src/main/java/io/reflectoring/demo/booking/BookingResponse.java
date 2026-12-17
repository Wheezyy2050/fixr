package io.reflectoring.demo.booking;

import java.time.Instant;

public record BookingResponse(
        Long id,
        Long jobId,
        String jobTitle,
        Long providerId,
        String providerName,
        Long customerId,
        String customerName,
        String message,
        BookingStatus status,
        Instant createdAt) {
}