package io.reflectoring.demo.job;

import io.reflectoring.demo.provider.Trade;

import java.time.Instant;

/*
 * What a provider sees on the open-jobs board. Deliberately contains no
 * customer identity, street address, contact details or completion PIN.
 */
public record OpenJobResponse(
        Long id,
        String title,
        Trade trade,
        String description,
        String area,
        Double distanceKm,
        Instant createdAt) {
}
