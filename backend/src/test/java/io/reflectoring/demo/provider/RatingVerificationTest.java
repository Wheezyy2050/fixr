package io.reflectoring.demo.provider;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RatingVerificationTest {

    @Test
    void tooFewReviewsDoNotEarnVerifiedPro() {
        assertFalse(RatingVerification.isVerified(4, 5.0, 5, 4.5));
    }

    @Test
    void aLowAverageDoesNotEarnVerifiedPro() {
        assertFalse(RatingVerification.isVerified(5, 4.49, 5, 4.5));
    }

    @Test
    void exactReviewAndAverageThresholdEarnsVerifiedPro() {
        assertTrue(RatingVerification.isVerified(5, 4.5, 5, 4.5));
    }

    @Test
    void fallingBelowTheAverageThresholdRemovesVerifiedPro() {
        assertTrue(RatingVerification.isVerified(5, 5.0, 5, 4.5));
        assertFalse(RatingVerification.isVerified(6, 4.33, 5, 4.5));
    }
}
