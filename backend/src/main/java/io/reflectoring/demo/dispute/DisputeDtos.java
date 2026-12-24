package io.reflectoring.demo.dispute;

import io.reflectoring.demo.booking.BookingStatus;
import io.reflectoring.demo.job.JobStatus;

import java.time.Instant;
import java.util.List;

/* Shared data transfer objects for the dispute workflow. */

record OpenDisputeRequest(String reason) {}

record DisputeResponse(
    Long id,
    Long bookingId,
    String jobTitle,
    String jobTrade,
    JobStatus jobStatus,
    BookingStatus bookingStatus,
    String openedByName,
    String openedByEmail,
    String reason,
    String status,
    String outcome,
    String resolutionNote,
    String resolvedByName,
    Instant createdAt,
    Instant updatedAt,
    Instant resolvedAt
) {}

record DisputeSummary(
    Long id,
    Long bookingId,
    Long jobId,
    String jobTitle,
    String jobTrade,
    String customerName,
    String providerName,
    String status,
    String reason,
    Instant createdAt,
    Instant updatedAt
) {}

record MessageThreadItem(
    Long id,
    Long senderId,
    boolean senderIsMe,
    String body,
    List<String> attachments,
    Instant createdAt
) {}

record DisputeDetail(
    Long id,
    Long bookingId,
    Long jobId,
    String jobTitle,
    String jobTrade,
    JobStatus jobStatus,
    BookingStatus bookingStatus,
    String customerName,
    String providerName,
    String status,
    String reason,
    String outcome,
    String resolutionNote,
    String openedByName,
    String resolvedByName,
    Instant createdAt,
    Instant updatedAt,
    Instant resolvedAt,
    String jobArea,
    String jobStreetAddress,
    List<String> includedItems,
    List<String> excludedItems,
    Integer estimatedDurationMinutes,
    List<MessageThreadItem> messages,
    List<JobPhotoRef> photos
) {}

record JobPhotoRef(
    Long id,
    String kind,
    String contentType,
    long sizeBytes,
    Instant createdAt,
    String url,
    boolean canView
) {}

record ResolveRequest(DisputeOutcome outcome, String resolutionNote) {}
