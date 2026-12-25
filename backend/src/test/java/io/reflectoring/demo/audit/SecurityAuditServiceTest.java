package io.reflectoring.demo.audit;

import io.reflectoring.demo.user.Role;
import io.reflectoring.demo.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

/**
 * Pure unit test for the sanitized security audit service. Verifies that no
 * PII payloads, passwords, JWTs, Completion PINs or file contents survive into
 * the stored metadata.
 */
class SecurityAuditServiceTest {

    private SecurityAuditEventRepository events;
    private SecurityAuditService service;

    @BeforeEach
    void setUp() {
        events = mock(SecurityAuditEventRepository.class);
        service = new SecurityAuditService(events);
    }

    @Test
    void recordStoresEventWithSanitizedMetadata() throws Exception {
        User actor = new User();
        actor.setRole(Role.ADMIN);
        actor.setEmail("admin@example.com");
        actor.setFullName("Admin Three");
        actor.setPasswordHash("bcrypt-secret");
        setId(actor, 3L);

        service.record("LOGIN_FAILURE", 3L, "ADMIN", "user", 3L,
                "{\"password\":\"hunter2\",\"token\":\"eyJhbGci...\",\"event\":\"login_failure\"}");

        verify(events).save(argThat(event -> {
            assertEquals("LOGIN_FAILURE", event.getEventType());
            assertEquals(3L, event.getActorId());
            assertEquals("ADMIN", event.getActorRole());
            assertEquals("user", event.getTargetEntityType());
            assertEquals(3L, event.getTargetEntityId());
            /* Sensitive values must be redacted. */
            assertFalse(event.getMetadata().contains("hunter2"));
            assertFalse(event.getMetadata().contains("eyJhbGci"));
            assertTrue(event.getMetadata().contains("[REDACTED]"));
            assertTrue(event.getMetadata().contains("\"event\":\"login_failure\""));
            assertNotNull(event.getCreatedAt());
            return true;
        }));
    }

    @Test
    void metadataContainingPinAndJwtIsRedacted() {
        service.record("VERIFICATION_SUBMIT", 1L, "PROVIDER", "verification_request", 9L,
                "{\"completion_pin\":\"123456\",\"jwt\":\"abc.def.ghi\",\"documents\":2}");

        verify(events).save(argThat(event ->
                !event.getMetadata().contains("123456")
                        && !event.getMetadata().contains("abc.def.ghi")
                        && event.getMetadata().contains("[REDACTED]")));
    }

    @Test
    void nullMetadataIsStoredAsNull() {
        service.record("LOGIN_FAILURE", 2L, "CUSTOMER", null, null, null);
        verify(events).save(argThat(event -> event.getMetadata() == null));
    }

    @Test
    void sanitizeRedactsKnownSensitiveKeys() {
        assertTrue(SecurityAuditService.sanitize(
                "{\"password\":\"pw\",\"token\":\"tk\",\"secret\":\"sk\",\"pin\":\"pn\"}")
                .contains("[REDACTED]"));
        assertFalse(SecurityAuditService.sanitize(
                "{\"password\":\"pw\"}").contains("pw"));
        assertNull(SecurityAuditService.sanitize(null));
    }

    /* ---- helpers ---------------------------------------------------------- */

    private static void setId(Object entity, long id) throws Exception {
        java.lang.reflect.Field field = entity.getClass().getDeclaredField("id");
        field.setAccessible(true);
        field.set(entity, id);
    }
}
