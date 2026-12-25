package io.reflectoring.demo.consent;

import io.reflectoring.demo.audit.SecurityAuditService;
import io.reflectoring.demo.user.Role;
import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Pure unit test for POPIA consent tracking. No database, no HTTP, no Spring
 * context.
 */
class PopiaConsentServiceTest {

    private PopiaConsentRepository consents;
    private UserRepository users;
    private SecurityAuditService audit;
    private PopiaConsentService service;

    private final User user = new User();

    @BeforeEach
    void setUp() throws Exception {
        consents = mock(PopiaConsentRepository.class);
        users = mock(UserRepository.class);
        audit = mock(SecurityAuditService.class);
        service = new PopiaConsentService(consents, users, audit, "v1.0");

        user.setEmail("pro@example.com");
        user.setRole(Role.PROVIDER);
        user.setFullName("Pro Seven");
        user.setPasswordHash("bcrypt-hash");
        setId(user, 7L);
    }

    @Test
    void noConsentRecordedMeansUploadIsRejected() {
        when(users.findById(7L)).thenReturn(Optional.of(user));
        when(consents.existsByUserAndConsentTypeAndPolicyVersionAndStatusAndWithdrawnAtIsNull(
                any(User.class), any(PopiaConsent.ConsentType.class), eq("v1.0"),
                eq(PopiaConsent.ConsentStatus.GRANTED))).thenReturn(false);

        assertThrows(RuntimeException.class,
                () -> service.requireDocumentUploadConsent(7L));
    }

    @Test
    void activeConsentAllowsUpload() {
        when(users.findById(7L)).thenReturn(Optional.of(user));
        when(consents.existsByUserAndConsentTypeAndPolicyVersionAndStatusAndWithdrawnAtIsNull(
                any(User.class), any(PopiaConsent.ConsentType.class), eq("v1.0"),
                eq(PopiaConsent.ConsentStatus.GRANTED))).thenReturn(true);

        /* Should not throw. */
        service.requireDocumentUploadConsent(7L);
    }

    @Test
    void grantConsentRecordsActiveRowAndAudits() {
        when(users.findById(7L)).thenReturn(Optional.of(user));
        when(consents.findByUserOrderByGrantedAtDesc(user)).thenReturn(java.util.List.of());

        PopiaConsent[] captured = { new PopiaConsent() };
        captured[0].setId(42L);
        when(consents.save(any(PopiaConsent.class))).thenAnswer(inv -> {
            captured[0] = inv.getArgument(0);
            return captured[0];
        });

        PopiaConsent granted = service.grantConsent(7L, PopiaConsent.ConsentType.VERIFICATION_DOCUMENTS,
                "Identity document upload");

        assertEquals(PopiaConsent.ConsentStatus.GRANTED, granted.getStatus());
        assertEquals("v1.0", granted.getPolicyVersion());
        assertEquals("Identity document upload", granted.getPurpose());
        assertTrue(granted.isActive());
        assertNotNull(granted.getGrantedAt());
        verify(audit).record("CONSENT_GRANTED", 7L, "PROVIDER",
                "popia_consent", granted.getId(),
                "type=VERIFICATION_DOCUMENTS policy=v1.0");
    }

    @Test
    void withdrawConsentHaltsFurtherProcessing() {
        PopiaConsent active = new PopiaConsent();
        active.setId(9L);
        active.setUser(user);
        active.setConsentType(PopiaConsent.ConsentType.CREDENTIAL_PROCESSING);
        active.setPolicyVersion("v1.0");
        active.setStatus(PopiaConsent.ConsentStatus.GRANTED);
        active.setGrantedAt(Instant.now());

        when(users.findById(7L)).thenReturn(Optional.of(user));
        when(consents.findByUserOrderByGrantedAtDesc(user)).thenReturn(java.util.List.of(active));
        when(consents.save(any(PopiaConsent.class))).thenAnswer(inv -> inv.getArgument(0));

        service.withdrawConsent(7L, PopiaConsent.ConsentType.CREDENTIAL_PROCESSING);

        assertEquals(PopiaConsent.ConsentStatus.WITHDRAWN, active.getStatus());
        assertNotNull(active.getWithdrawnAt());
        assertFalse(active.isActive());
        verify(audit).record("CONSENT_WITHDRAWN", 7L, "PROVIDER",
                "popia_consent", 9L,
                "type=CREDENTIAL_PROCESSING policy=v1.0");
    }

    @Test
    void consentStatusReturnsNullWhenNeverRecorded() {
        when(users.findById(7L)).thenReturn(Optional.of(user));
        when(consents.findFirstByUserAndConsentTypeAndPolicyVersionOrderByGrantedAtDesc(
                any(User.class), any(PopiaConsent.ConsentType.class), eq("v1.0")))
                .thenReturn(Optional.empty());

        assertNull(service.consentStatus(7L, PopiaConsent.ConsentType.VERIFICATION_DOCUMENTS));
    }

    /* ---- helpers ---------------------------------------------------------- */

    private static void setId(Object entity, long id) throws Exception {
        java.lang.reflect.Field field = entity.getClass().getDeclaredField("id");
        field.setAccessible(true);
        field.set(entity, id);
    }
}
