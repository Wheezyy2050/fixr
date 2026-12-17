package io.reflectoring.demo.job;

import io.reflectoring.demo.provider.Trade;

import java.time.Instant;

public record JobResponse(
        Long id,
        Long customerId,
        Trade trade,
        String title,
        String description,
        String area,
        JobStatus status,
        Instant createdAt) {
}