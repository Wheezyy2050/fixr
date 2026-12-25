package io.reflectoring.demo.booking;

import io.reflectoring.demo.job.JobStatus;
import io.reflectoring.demo.provider.Trade;

import java.time.Instant;
import java.math.BigDecimal;
import java.util.List;

public record BookingResponse(
        Long id,
        Long jobId,
        String jobTitle,
        String jobDescription,
        String jobArea,
        JobStatus jobStatus,
        List<String> jobPhotoUrls,
        String jobStreetAddress,
        boolean jobAddressHidden,
        Double distanceKm,
        Long providerId,
        String providerName,
        List<Trade> providerTrades,
        Long customerId,
        String customerName,
        String message,
        BookingStatus status,
        Instant createdAt,
        BigDecimal callOutFee,
        BigDecimal labor,
        BigDecimal parts,
        String eta,
        Instant etaUpdatedAt,
        String cancellationReason,
        Instant cancelledAt,
        String disputeReason,
        Instant disputedAt,
        java.util.List<String> completionPhotoUrls,
        String completionPin,
        List<String> includedItems,
        List<String> excludedItems,
        Integer estimatedDurationMinutes,
        String providerWhatsAppNumber,
        boolean providerHasWhatsapp,
        BigDecimal agreedPrice,
        String agreedPriceNote,
        Instant jobUpdatedAt,
        boolean reviewed,
        Integer reviewRating,
        AgreedPriceStatus agreedPriceStatus,
        String priceDeclineReason,
        Instant priceRespondedAt,
        /* Batch E9: cancellation actor + reschedule window (safe for both roles). */
        String cancelledBy,
        Instant rescheduleRequestedFor,
        String rescheduleNote,
        Instant rescheduleRequestedAt,
        RescheduleStatus rescheduleStatus,
        Instant rescheduleRespondedAt) {
}
