package io.reflectoring.demo.job;

import io.reflectoring.demo.provider.Trade;
import jakarta.validation.constraints.*;

public record JobRequest(
        @NotNull Trade trade,
        @NotBlank @Size(max = 120) String title,
        @NotBlank @Size(max = 2000) String description,
        @NotBlank String area,
        @Size(max = 200) String streetAddress,
        @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
        @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude) {
}
