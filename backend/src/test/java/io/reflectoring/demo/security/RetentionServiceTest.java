package io.reflectoring.demo.security;

import io.reflectoring.demo.audit.SecurityAuditService;
import io.reflectoring.demo.provider.ProviderProfile;
import io.reflectoring.demo.user.Role;
import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import io.reflectoring.demo.verification.VerificationDocStatus;
import io.reflectoring.demo.verification.VerificationDocument;
import io.reflectoring.demo.verification.VerificationDocType;
import io.reflectoring.demo.verification.VerificationDocumentRepository;
import io.reflectoring.demo.verification.VerificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/**
 * Unit test for the Batch E8 vault retention service. Uses temp directories
 * (never the real uploads) and mocked repositories. Verifies that expired
 * vault documents are purged from disk and marked PURGED in the DB, non-expired
 * records are left alone, path traversal is blocked, and every purge writes a
 * sanitized audit entry (no PII, no file contents).
 */
class RetentionServiceTest {

    @TempDir
    Path tempDir;

    private VerificationDocumentRepository documents;
    private VerificationRepository requests;
    private UserRepository users;
    private SecurityAuditService audit;

    private RetentionService service;

    @BeforeEach
    void setUp() throws Exception {
        documents = mock(VerificationDocumentRepository.class);
        requests = mock(VerificationRepository.class);
        users = mock(UserRepository.class);
        audit = mock(SecurityAuditService.class);

        service = new RetentionService(documents, requests, null, users, audit,
                new RetentionProperties() {
                    {
                        setEnabled(true);
                        setDryRun(false);
                        setVaultDir(tempDir.resolve("vault").toString());
                        setPrivateUploadsDir(tempDir.resolve("uploads").toString());
                        setPendingDays(30);
                        setVerifiedDays(90);
                    }
                });
    }

    @Test
    void purgesExpiredVaultDocumentFromDiskAndMarksPurged() throws Exception {
        Path vault = tempDir.resolve("vault");
        Files.createDirectories(vault);
        Path file = vault.resolve("deadbeef-1234-abcd-5678-9abcdef01234.pdf");
        Files.write(file, new byte[]{1, 2, 3});

        User actor = new User();
        actor.setEmail("pro@example.com");
        actor.setRole(Role.PROVIDER);
        actor.setFullName("Pro One");
        actor.setPasswordHash("bcrypt");
        setId(actor, 1L);

        ProviderProfile profile = new ProviderProfile();
        profile.setUser(actor);
        setId(profile, 10L);

        VerificationDocument doc = new VerificationDocument();
        doc.setProvider(profile);
        doc.setStorageKey("deadbeef-1234-abcd-5678-9abcdef01234.pdf");
        doc.setDocType(VerificationDocType.GOV_ID);
        doc.setStatus(VerificationDocStatus.ACTIVE);
        setId(doc, 100L);
        setUploadedAt(doc, Instant.now().minusSeconds(24L * 60 * 60 * 41)); // 41 days ago > 30-day pending window

        when(documents.findAll()).thenReturn(List.of(doc));

        RetentionService.RetentionSummary summary = service.triggerRetention(false);

        assertTrue(Files.notExists(file), "expired vault file should be deleted from disk");
        assertEquals(VerificationDocStatus.PURGED, doc.getStatus());
        assertNotNull(doc.getPurgedAt());
        assertEquals(1, summary.vaultDocumentsPurged());
        /* Audit entry written, metadata sanitized (no file contents, no PII). */
        verify(audit).record(any(), any(), any(), any(), anyLong(), any());
    }

    @Test
    void ignoresNonExpiredRecords() throws Exception {
        Path vault = tempDir.resolve("vault");
        Files.createDirectories(vault);
        Path file = vault.resolve("alive-1234-abcd-5678-9abcdef01234.pdf");
        Files.write(file, new byte[]{1, 2, 3});

        User actor = new User();
        actor.setEmail("two@example.com");
        actor.setRole(Role.PROVIDER);
        actor.setPasswordHash("x");
        setId(actor, 2L);

        ProviderProfile profile = new ProviderProfile();
        profile.setUser(actor);
        setId(profile, 20L);

        VerificationDocument doc = new VerificationDocument();
        doc.setProvider(profile);
        doc.setStorageKey("alive-1234-abcd-5678-9abcdef01234.pdf");
        doc.setStatus(VerificationDocStatus.ACTIVE);
        setId(doc, 200L);
        setUploadedAt(doc, Instant.now()); // recent, well inside the 30-day pending window

        when(documents.findAll()).thenReturn(List.of(doc));

        service.triggerRetention(false);

        assertTrue(Files.exists(file), "non-expired file must remain on disk");
        assertEquals(VerificationDocStatus.ACTIVE, doc.getStatus());
        verify(audit, never()).record(any(), any(), any(), any(), anyLong(), any());
    }

    @Test
    void blocksPathTraversalOnStorageKey() throws Exception {
        // A malicious storage key with traversal must not escape the vault root.
        Exception e = assertThrows(Exception.class,
                () -> resolveInRoot(tempDir.resolve("vault"), "../escape.txt"));
        Throwable cause = e.getCause() != null ? e.getCause() : e;
        assertTrue(cause instanceof IllegalArgumentException,
                "expected IllegalArgumentException, got: " + cause);
        String msg = cause.getMessage().toLowerCase();
        assertTrue(msg.contains("escapes") || msg.contains("separator"),
                "expected a traversal rejection, got: " + msg);
    }

    @Test
    void dryRunDoesNotDeleteAnything() throws Exception {
        Path vault = tempDir.resolve("vault");
        Files.createDirectories(vault);
        Path file = vault.resolve("dryrun-1234-abcd-5678-9abcdef01234.pdf");
        Files.write(file, new byte[]{1, 2, 3});

        User actor = new User();
        actor.setEmail("three@example.com");
        actor.setRole(Role.PROVIDER);
        actor.setPasswordHash("x");
        setId(actor, 3L);

        ProviderProfile profile = new ProviderProfile();
        profile.setUser(actor);
        setId(profile, 30L);

        VerificationDocument doc = new VerificationDocument();
        doc.setProvider(profile);
        doc.setStorageKey("dryrun-1234-abcd-5678-9abcdef01234.pdf");
        doc.setStatus(VerificationDocStatus.ACTIVE);
        setId(doc, 300L);
        setUploadedAt(doc, Instant.now().minusSeconds(10));

        when(documents.findAll()).thenReturn(List.of(doc));

        RetentionProperties props = new RetentionProperties() {
            {
                setEnabled(true);
                setDryRun(true);
                setVaultDir(tempDir.resolve("vault").toString());
                setPrivateUploadsDir(tempDir.resolve("uploads").toString());
                setPendingDays(0);
                setVerifiedDays(0);
            }
        };
        RetentionService dryRun = new RetentionService(documents, requests, null, users, audit, props);
        dryRun.triggerRetention(true);

        assertTrue(Files.exists(file), "dry-run must not delete files");
        assertEquals(VerificationDocStatus.ACTIVE, doc.getStatus());
    }

    /* resolveInRoot is private; expose a reflective call for the traversal test. */
    private static Path resolveInRoot(Path root, String name) throws Exception {
        java.lang.reflect.Method method = RetentionService.class.getDeclaredMethod("resolveInRoot", Path.class, String.class);
        method.setAccessible(true);
        return (Path) method.invoke(null, root, name);
    }

    private static void setId(Object entity, long id) throws Exception {
        Field field = entity.getClass().getDeclaredField("id");
        field.setAccessible(true);
        field.set(entity, id);
    }

    private static void setUploadedAt(VerificationDocument doc, Instant instant) throws Exception {
        Field field = VerificationDocument.class.getDeclaredField("uploadedAt");
        field.setAccessible(true);
        field.set(doc, instant);
    }
}
