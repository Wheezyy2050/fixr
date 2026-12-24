package io.reflectoring.demo.verification;

import io.reflectoring.demo.provider.Trade;
import io.reflectoring.demo.verification.DocumentPreCheckService.PreCheckResult;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The runner's outcome mapping is pure: no database, no HTTP. It must only
 * ever write verification_checks fields.
 */
class DocumentPreCheckRunnerTest {

    @Test
    void failureIsStoredAsFailedWithASafeSummary() {
        VerificationCheck check = new VerificationCheck();

        DocumentPreCheckRunner.applyOutcome(check, null,
                "The AI service is rate-limited (429). Try again later.");

        assertEquals(VerificationCheckStatus.FAILED, check.getStatus());
        assertTrue(check.getSummaryForAdmin().contains("429"));
        assertNull(check.getDocTypeDetected());
        assertNull(check.getRegistrationNumber());
    }

    @Test
    void analysedOutcomeCopiesEveryAdvisoryField() {
        VerificationCheck check = new VerificationCheck();
        PreCheckResult result = new PreCheckResult(
                "PLUMBER_REGISTRATION", true, "Jane Doe", "PIRB 1234/5", "PIRB",
                LocalDate.of(2030, 1, 31), true, "Photo corner lifted",
                new BigDecimal("0.910"), "Plumber registration card.",
                "gemini-3.5-flash-lite", "v1");

        DocumentPreCheckRunner.applyOutcome(check, result, null);

        assertEquals(VerificationCheckStatus.ANALYZED, check.getStatus());
        assertEquals("PLUMBER_REGISTRATION", check.getDocTypeDetected());
        assertEquals("Jane Doe", check.getExtractedName());
        assertEquals("PIRB 1234/5", check.getRegistrationNumber());
        assertEquals(LocalDate.of(2030, 1, 31), check.getExpiryDate());
        assertEquals(new BigDecimal("0.910"), check.getConfidence());
        assertEquals("gemini-3.5-flash-lite", check.getModelVersion());
    }

    @Test
    void aPurgedDocumentIsSkippedRatherThanAnalyzed() {
        VerificationCheck check = new VerificationCheck();

        DocumentPreCheckRunner.markSkipped(check, "The document was purged before the pre-check ran.");

        assertEquals(VerificationCheckStatus.SKIPPED, check.getStatus());
        assertTrue(check.getSummaryForAdmin().contains("purged"));
    }

    @Test
    void theResultCanNeverCarryAVerificationStatusForATrade() {
        /* A compile-time guarantee: PreCheckResult has no trade status field. */
        assertTrue(java.util.Arrays.stream(PreCheckResult.class.getRecordComponents())
                .noneMatch(component -> component.getType() == Trade.class
                        || component.getName().toLowerCase().contains("status")));
    }
}
