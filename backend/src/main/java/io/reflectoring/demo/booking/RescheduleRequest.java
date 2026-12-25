package io.reflectoring.demo.booking;

import jakarta.validation.constraints.Size;

import java.time.Instant;

/** A provider's proposed new date/time window for an accepted booking. */
public record RescheduleRequest(Instant requestedFor, @Size(max = 500) String note) {
}
