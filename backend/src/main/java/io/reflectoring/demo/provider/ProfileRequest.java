package io.reflectoring.demo.provider;

import jakarta.validation.constraints.*;

import java.util.List;

/*
 * `trade` is the legacy single trade. New clients send `trades` (the full set)
 * and optionally `primaryTrade`; when `trades` is omitted, `trade` is used as
 * the whole set, so old clients keep working.
 */
public record ProfileRequest(
        Trade trade,
        List<String> trades,
        String primaryTrade,
        @NotBlank String area,
        @Size(max = 1000) String bio,
        @Min(0) @Max(60) Integer yearsExperience,
        @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
        @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude,
        @Min(1) @Max(100) Integer serviceRadiusKm,
        Boolean shareDistance,
        Boolean clearLocation,
        AvailabilityStatus availability,
        String whatsappNumber) {
}
