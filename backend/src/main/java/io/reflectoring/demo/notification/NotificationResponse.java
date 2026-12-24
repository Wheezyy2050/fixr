package io.reflectoring.demo.notification;

import io.reflectoring.demo.job.JobStatus;
import io.reflectoring.demo.provider.Trade;

import java.time.Instant;

public record NotificationResponse(
        Long id,
        Long jobId,
        Trade tradeCategory,
        String title,
        String message,
        boolean read,
        Instant createdAt,
        String jobArea,
        JobStatus jobStatus) {

    public static NotificationResponse from(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getJob().getId(),
                notification.getTradeCategory(),
                notification.getTitle(),
                notification.getMessage(),
                notification.isRead(),
                notification.getCreatedAt(),
                notification.getJob().getArea(),
                notification.getJob().getStatus());
    }
}
