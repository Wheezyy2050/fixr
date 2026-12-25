package io.reflectoring.demo.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure unit test for the in-memory sliding-window rate limiter. No Spring
 * context, no HTTP, no clock mocking needed.
 */
class RateLimiterTest {

    private RateLimiter limiter;

    @BeforeEach
    void setUp() {
        limiter = new RateLimiter();
    }

    @Test
    void attemptsWithinLimitAreAllowed() {
        assertTrue(limiter.attempt("login", "1.2.3.4", 5, Duration.ofMinutes(1)));
        assertTrue(limiter.attempt("login", "1.2.3.4", 5, Duration.ofMinutes(1)));
        assertTrue(limiter.attempt("login", "1.2.3.4", 5, Duration.ofMinutes(1)));
        assertTrue(limiter.attempt("login", "1.2.3.4", 5, Duration.ofMinutes(1)));
        assertTrue(limiter.attempt("login", "1.2.3.4", 5, Duration.ofMinutes(1)));
    }

    @Test
    void attemptBeyondLimitIsRejectedWithRetryAfter() {
        for (int i = 0; i < 5; i++) {
            assertTrue(limiter.attempt("login", "1.2.3.4", 5, Duration.ofMinutes(1)));
        }
        assertFalse(limiter.attempt("login", "1.2.3.4", 5, Duration.ofMinutes(1)));
        assertTrue(limiter.retryAfterSeconds("login", "1.2.3.4", Duration.ofMinutes(1)) > 0);
    }

    @Test
    void differentScopesAndIdentifiersAreIndependent() {
        assertTrue(limiter.attempt("login", "1.2.3.4", 1, Duration.ofMinutes(1)));
        assertFalse(limiter.attempt("login", "1.2.3.4", 1, Duration.ofMinutes(1)));
        /* Same IP, different scope is still allowed. */
        assertTrue(limiter.attempt("register", "1.2.3.4", 1, Duration.ofMinutes(1)));
        /* Different IP, same scope is allowed. */
        assertTrue(limiter.attempt("login", "5.6.7.8", 1, Duration.ofMinutes(1)));
    }

    @Test
    void resetClearsTheWindow() {
        assertTrue(limiter.attempt("login", "1.2.3.4", 1, Duration.ofMinutes(1)));
        assertFalse(limiter.attempt("login", "1.2.3.4", 1, Duration.ofMinutes(1)));
        limiter.reset("login", "1.2.3.4");
        assertTrue(limiter.attempt("login", "1.2.3.4", 1, Duration.ofMinutes(1)));
    }

    @Test
    void retryAfterIsZeroWhenNoAttemptsRecorded() {
        assertEquals(0L, limiter.retryAfterSeconds("login", "1.2.3.4", Duration.ofMinutes(1)));
    }
}
