package io.reflectoring.demo.booking;

import java.time.Instant;
import java.util.List;

public record BookingResponse(
        Long id,
        Long jobId,
        String jobTitle,
        String jobDescription,
        String jobArea,
        List<String> jobPhotoUrls,
        Long providerId,
        String providerName,
        Long customerId,
        String customerName,
        String message,
        BookingStatus status,
        Instant createdAt) {
}