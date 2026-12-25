package io.reflectoring.demo.audit;

import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import io.reflectoring.demo.user.AdminAuthority;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * ADMIN-only read endpoint for the security audit trail (Batch E8).
 *
 * <p>CUSTOMER and PROVIDER receive 403. Rows are strictly sanitized: no PII
 * payloads, passwords, JWTs, Completion PINs or file contents (actor is a
 * reference id only; metadata is sanitized on write).</p>
 */
@RestController
@RequestMapping("/api/security/audit")
public class SecurityAuditController {

    private final SecurityAuditEventRepository events;
    private final UserRepository users;

    public SecurityAuditController(SecurityAuditEventRepository events, UserRepository users) {
        this.events = events;
        this.users = users;
    }

    /** Paginated audit events, most recent first. ADMIN only. */
    @GetMapping
    public Page<AuditEventView> list(@AuthenticationPrincipal Jwt jwt,
                                     @PageableDefault(size = 25, sort = "createdAt.desc") Pageable pageable) {
        User me = currentUser(jwt);
        AdminAuthority.requireAdmin(me);
        return events.findAllByOrderByCreatedAtDesc(pageable)
                .map(AuditEventView::new);
    }

    private User currentUser(Jwt jwt) {
        return users.findByEmail(jwt.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown user"));
    }

    /* ---------------------------------------------------------------- View (sanitized, no PII) */

    public record AuditEventView(Long id, String eventType, Long actorId, String actorRole,
                                 String targetEntityType, Long targetEntityId, String metadata,
                                 java.time.Instant createdAt) {
        public AuditEventView(SecurityAuditEvent e) {
            this(e.getId(), e.getEventType(), e.getActorId(), e.getActorRole(),
                    e.getTargetEntityType(), e.getTargetEntityId(), e.getMetadata(), e.getCreatedAt());
        }
    }
}
