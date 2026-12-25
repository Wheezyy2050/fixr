package io.reflectoring.demo.security;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Deque;
import java.util.LinkedList;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight in-memory sliding-window rate limiter (Batch E8).
 *
 * <p>No Redis: one shared ConcurrentHashMap keyed by (scope, identifier). Each
 * key holds a deque of request timestamps within the current window. Old
 * entries are pruned on every check, so memory stays bounded and the check is
 * O(window size). Not distributed across instances; for the beta single-instance
 * deployment that is exactly what we want.</p>
 *
 * <p>Thread-safe. Instances are keyed by scope so different endpoints keep
 * independent windows.</p>
 */
@Component
public class RateLimiter {

    private final Map<String, Deque<Instant>> windows = new ConcurrentHashMap<>();

    /**
     * Records an attempt for (scope, identifier) and returns whether it is
     * still within the allowed window.
     *
     * @param scope        e.g. "login", "verification-upload"
     * @param identifier   e.g. an IP address or user id
     * @param maxAttempts  attempts allowed in the window
     * @param window       window length
     * @return true if the attempt is allowed (under the limit), false if it
     *         exceeds the limit and should be rejected with 429.
     */
    public boolean attempt(String scope, String identifier, int maxAttempts, Duration window) {
        String key = scope + "|" + identifier;
        Deque<Instant> deque = windows.computeIfAbsent(key, k -> new LinkedList<>());
        Instant now = Instant.now();
        Instant cutoff = now.minus(window);

        synchronized (deque) {
            /* Prune entries that fell out of the sliding window. */
            while (!deque.isEmpty() && deque.peekFirst().isBefore(cutoff)) {
                deque.pollFirst();
            }
            if (deque.size() >= maxAttempts) {
                return false; /* over the limit */
            }
            deque.addLast(now);
            return true;
        }
    }

    /** Returns the number of seconds until the oldest entry for (scope, identifier) leaves the window. */
    public long retryAfterSeconds(String scope, String identifier, Duration window) {
        String key = scope + "|" + identifier;
        Deque<Instant> deque = windows.get(key);
        if (deque == null || deque.isEmpty()) {
            return 0;
        }
        synchronized (deque) {
            Instant oldest = deque.peekFirst();
            if (oldest == null) return 0;
            long seconds = oldest.plus(window).getEpochSecond() - Instant.now().getEpochSecond();
            return seconds > 0 ? seconds : 0;
        }
    }

    /** Clears the window for (scope, identifier) — used in tests to reset state. */
    public void reset(String scope, String identifier) {
        windows.remove(scope + "|" + identifier);
    }
}
