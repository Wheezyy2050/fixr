package io.reflectoring.demo.booking;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record BookingRequest(
        @NotNull Long jobId,
        @NotNull Long providerId,
        @Size(max = 500) String message) {
}