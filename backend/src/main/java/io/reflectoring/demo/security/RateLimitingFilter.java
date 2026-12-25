package io.reflectoring.demo.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Batch E8 rate-limiting filter. Applies a sliding window to the sensitive
 * routes and returns 429 + Retry-After + a JSON body matching Fixr's error
 * format when a limit is exceeded.
 *
 * <p>Paths are matched by prefix so the same limit covers /api/auth/login,
 * /api/auth/register, /api/verification/*, etc. Authentication is not required
 * to be rate-limited: the identifier is the remote address (falling back to
 * "unknown") so unauthenticated login/register abuse is curtailed too.</p>
 */
@Component
public class RateLimitingFilter extends OncePerRequestFilter {

    private static final String AUTH_LOGIN = "/api/auth/login";
    private static final String AUTH_REGISTER = "/api/auth/register";
    private static final String VERIFICATION_UPLOAD = "/api/verification";
    private static final String PROVIDER_VERIFICATION_UPLOAD = "/api/providers/me/verification";
    private static final String GEMINI = "/api/verification/";     // shadow-mode AI triggers
    private static final String MESSAGE = "/api/conversations/";   // message spam cap
    private static final String JOB_CREATE = "/api/jobs";          // job-creation spam cap

    private final RateLimiter limiter;
    private final RateLimitProperties properties;

    public RateLimitingFilter(RateLimiter limiter, RateLimitProperties properties) {
        this.limiter = limiter;
        this.properties = properties;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws jakarta.servlet.ServletException, IOException {
        if (!properties.isEnabled()) {
            filterChain.doFilter(request, response);
            return;
        }

        String path = request.getRequestURI();
        String method = request.getMethod();

        /* Identify the sensitive route and its limit. */
        RouteLimit limit = routeLimit(path, method);
        if (limit == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String identifier = request.getRemoteAddr();
        if (identifier == null || identifier.isBlank()) {
            identifier = "unknown";
        }

        if (!limiter.attempt(limit.scope(), identifier,
                limit.maxAttempts(), limit.window())) {
            writeRateLimited(response, limit, identifier);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private RouteLimit routeLimit(String path, String method) {
        if (!properties.isEnabled()) {
            return null;
        }
        if (path.equals(AUTH_LOGIN) && "POST".equals(method)) {
            return new RouteLimit("login",
                    properties.getLogin().getMaxAttempts(),
                    properties.getLogin().getWindow());
        }
        if (path.equals(AUTH_REGISTER) && "POST".equals(method)) {
            return new RouteLimit("register",
                    properties.getRegister().getMaxAttempts(),
                    properties.getRegister().getWindow());
        }
        if (path.startsWith(VERIFICATION_UPLOAD) && "POST".equals(method)) {
            return new RouteLimit("verification-upload",
                    properties.getVerificationUpload().getMaxAttempts(),
                    properties.getVerificationUpload().getWindow());
        }
        if (path.startsWith(PROVIDER_VERIFICATION_UPLOAD) && "POST".equals(method)) {
            return new RouteLimit("verification-upload",
                    properties.getVerificationUpload().getMaxAttempts(),
                    properties.getVerificationUpload().getWindow());
        }
        if (path.startsWith(GEMINI)) {
            return new RouteLimit("gemini",
                    properties.getGemini().getMaxAttempts(),
                    properties.getGemini().getWindow());
        }
        if (path.startsWith(MESSAGE) && "POST".equals(method)) {
            return new RouteLimit("message",
                    properties.getMessage().getMaxAttempts(),
                    properties.getMessage().getWindow());
        }
        if (path.startsWith(JOB_CREATE) && "POST".equals(method)) {
            return new RouteLimit("job-create",
                    properties.getJobCreate().getMaxAttempts(),
                    properties.getJobCreate().getWindow());
        }
        return null;
    }

    private void writeRateLimited(HttpServletResponse response, RouteLimit limit, String identifier) throws IOException {
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        long retryAfter = limiter.retryAfterSeconds(limit.scope(), identifier, limit.window());
        response.setHeader("Retry-After", String.valueOf(retryAfter));
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        String json = "{\"message\":\"Too many requests. Try again in "
                + retryAfter + " seconds.\",\"status\":" + HttpStatus.TOO_MANY_REQUESTS.value() + "}";
        response.getWriter().write(json);
    }

    /** One route's limit configuration. */
    private record RouteLimit(String scope, int maxAttempts, java.time.Duration window) {
    }
}
