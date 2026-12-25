package io.reflectoring.demo.security;

import io.reflectoring.demo.user.AdminAuthority;
import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

/**
 * ADMIN-only endpoints for the Batch E8 vault retention policy: a manual
 * trigger and a read-only status summary.
 */
@RestController
@RequestMapping("/api/security/retention")
public class RetentionController {

    private final RetentionService service;
    private final UserRepository users;

    public RetentionController(RetentionService service, UserRepository users) {
        this.service = service;
        this.users = users;
    }

    /** Manual trigger. Returns a sanitized summary (no PII). ADMIN only. */
    @PostMapping("/run")
    public RetentionService.RetentionSummary run(@AuthenticationPrincipal Jwt jwt,
                                                 @RequestParam(defaultValue = "true") boolean dryRun) {
        User me = currentUser(jwt);
        AdminAuthority.requireAdmin(me);
        return service.triggerRetention(dryRun);
    }

    /** Read-only status summary. ADMIN only. */
    @GetMapping("/status")
    public RetentionService.RetentionSummary status(@AuthenticationPrincipal Jwt jwt) {
        User me = currentUser(jwt);
        AdminAuthority.requireAdmin(me);
        return service.summary();
    }

    @ResponseStatus(HttpStatus.FORBIDDEN)
    @ExceptionHandler(Exception.class)
    public Map<String, Object> handle(Exception ex) {
        return Map.of("message", ex.getMessage(), "status", HttpStatus.FORBIDDEN.value());
    }

    private User currentUser(Jwt jwt) {
        return users.findByEmail(jwt.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown user"));
    }
}
