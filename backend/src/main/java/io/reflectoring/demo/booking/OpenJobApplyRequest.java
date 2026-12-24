package io.reflectoring.demo.booking;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/*
 * A provider taking an open job either directly (ACCEPT) or by sending a
 * priced quote the customer can approve (QUOTE).
 */
public record OpenJobApplyRequest(
        @NotNull Long jobId,
        @NotNull ApplyMode mode,
        @Size(max = 500) String message,
        @DecimalMin("0") BigDecimal callOutFee,
        @DecimalMin("0") BigDecimal labor,
        @DecimalMin("0") BigDecimal parts,
        @Size(max = 120) String eta,
        List<String> includedItems,
        List<String> excludedItems,
        Integer estimatedDurationMinutes) {

    public enum ApplyMode {
        ACCEPT,
        QUOTE
    }
}
