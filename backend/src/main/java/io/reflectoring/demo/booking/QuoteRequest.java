package io.reflectoring.demo.booking;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

public record QuoteRequest(
        @NotNull @DecimalMin("0") BigDecimal callOutFee,
        @NotNull @DecimalMin("0") BigDecimal labor,
        @NotNull @DecimalMin("0") BigDecimal parts,
        @NotBlank String eta,
        List<String> includedItems,
        List<String> excludedItems,
        Integer estimatedDurationMinutes) {
}
