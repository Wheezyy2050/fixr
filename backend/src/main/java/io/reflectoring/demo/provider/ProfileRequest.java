package io.reflectoring.demo.provider;

import jakarta.validation.constraints.*;

public record ProfileRequest(
        @NotNull Trade trade,
        @NotBlank String area,
        @Size(max = 1000) String bio,
        @Min(0) @Max(60) Integer yearsExperience) {
}