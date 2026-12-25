package io.reflectoring.demo.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Configuration for Batch E8 rate limiting. All values are readable from
 * environment variables or application.properties (e.g.
 * `fixr.rate-limit.login.max-attempts=5` or `FIXR_RATE_LIMIT_LOGIN_MAX_ATTEMPTS=5`).
 *
 * <p>Defaults are deliberately permissive for local dev and automated tests so
 * normal flows are never disrupted; tighten them per-environment at launch.</p>
 */
@Component
@ConfigurationProperties(prefix = "fixr.rate-limit")
public class RateLimitProperties {

    private boolean enabled = true;

    private final Endpoint login = new Endpoint(5, Duration.ofMinutes(1));
    private final Endpoint register = new Endpoint(3, Duration.ofMinutes(1));
    private final Endpoint verificationUpload = new Endpoint(10, Duration.ofMinutes(1));
    private final Endpoint gemini = new Endpoint(20, Duration.ofMinutes(1));
    private final Endpoint message = new Endpoint(30, Duration.ofMinutes(1));
    private final Endpoint jobCreate = new Endpoint(20, Duration.ofMinutes(1));

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public Endpoint getLogin() {
        return login;
    }

    public Endpoint getRegister() {
        return register;
    }

    public Endpoint getVerificationUpload() {
        return verificationUpload;
    }

    public Endpoint getGemini() {
        return gemini;
    }

    public Endpoint getMessage() {
        return message;
    }

    public Endpoint getJobCreate() {
        return jobCreate;
    }

    public static final class Endpoint {
        private int maxAttempts;
        private Duration window;

        public Endpoint() {
        }

        public Endpoint(int maxAttempts, Duration window) {
            this.maxAttempts = maxAttempts;
            this.window = window;
        }

        public int getMaxAttempts() {
            return maxAttempts;
        }

        public void setMaxAttempts(int maxAttempts) {
            this.maxAttempts = maxAttempts;
        }

        public Duration getWindow() {
            return window;
        }

        public void setWindow(Duration window) {
            this.window = window;
        }
    }
}
