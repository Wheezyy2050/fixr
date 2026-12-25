package io.reflectoring.demo.audit;

import io.reflectoring.demo.user.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.regex.Pattern;

/**
 * Sanitized security audit trail (Batch E8).
 *
 * <p>Events recorded: login failures / lockouts, registration, verification
 * submit / approve / reject, document downloads / deletes, consent grant /
 * withdrawal, retention purges.</p>
 *
 * <p>The metadata column must never contain PII payloads, passwords, JWTs,
 * Completion PINs or file contents. Callers pass already-sanitized metadata;
 * {@link #sanitize(String)} redacts common sensitive keys as a last line of
 * defence.</p>
 */
@Service
@Transactional(readOnly = true)
public class SecurityAuditService {

    private static final Pattern SENSITIVE = Pattern.compile(
            "(?i)\"(password|token|jwt|secret|pin|completion_pin|content|file_content|document_content)\\s*\":\"[^\"]*\"");

    private final SecurityAuditEventRepository events;

    public SecurityAuditService(SecurityAuditEventRepository events) {
        this.events = events;
    }

    /**
     * Records one audit event. The metadata must be sanitized (no PII, no
     * secrets, no file contents). Use {@link #sanitize(String)} on any
     * caller-built JSON before passing it here.
     */
    @Transactional
    public void record(String eventType, Long actorId, String actorRole,
                       String targetEntityType, Long targetEntityId, String metadata) {
        SecurityAuditEvent event = new SecurityAuditEvent();
        event.setEventType(eventType);
        event.setActorId(actorId);
        event.setActorRole(actorRole);
        event.setTargetEntityType(targetEntityType);
        event.setTargetEntityId(targetEntityId);
        event.setMetadata(sanitize(metadata));
        event.setCreatedAt(Instant.now());
        events.save(event);
    }

    /** Convenience: record with only an event type and actor. */
    @Transactional
    public void record(String eventType, Long actorId, String actorRole) {
        record(eventType, actorId, actorRole, null, null, null);
    }

    /** Convenience: record with actor and target. */
    @Transactional
    public void record(String eventType, Long actorId, String actorRole,
                       String targetEntityType, Long targetEntityId) {
        record(eventType, actorId, actorRole, targetEntityType, targetEntityId, null);
    }

    /**
     * Redacts the values of known sensitive JSON keys (password, token, jwt,
     * secret, pin, completion_pin, content, file_content, document_content) so
     * an audit row can never leak them even if a caller is careless.
     */
    public static String sanitize(String metadata) {
        if (metadata == null) return null;
        return SENSITIVE.matcher(metadata).replaceAll("\"$1\":\"[REDACTED]\"");
    }
}
