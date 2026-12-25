package io.reflectoring.demo.verification;

import io.reflectoring.demo.provider.ProviderProfile;
import io.reflectoring.demo.provider.ProviderProfileRepository;
import io.reflectoring.demo.provider.ProviderTrade;
import io.reflectoring.demo.provider.ProviderTradeId;
import io.reflectoring.demo.provider.ProviderTradeRepository;
import io.reflectoring.demo.provider.Trade;
import io.reflectoring.demo.user.Role;
import io.reflectoring.demo.user.User;
import io.reflectoring.demo.verification.VerificationDtos.AdminVerificationDetail;
import io.reflectoring.demo.audit.SecurityAuditService;
import io.reflectoring.demo.consent.PopiaConsentService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.lang.reflect.Field;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Pure unit test: no database, no HTTP, no Spring context. Verifies the
 * upload and admin-detail seams directly.
 */
class ProviderVerificationServiceTest {

    /* ------------------------------------------------------------------ */
    /* Re-upload on a VERIFIED trade surfaces for review (never auto-approve) */
    /* ------------------------------------------------------------------ */

    @Test
    void reUploadOnVerifiedTradeGoesBackToPendingForAdminReview() {
        ProviderProfile profile = mock(ProviderProfile.class);
        ProviderTrade row = new ProviderTrade(profile, Trade.PLUMBER);
        row.setVerificationStatus(TradeVerificationStatus.VERIFIED);
        when(profile.offers(Trade.PLUMBER)).thenReturn(true);
        when(profile.tradeRow(Trade.PLUMBER)).thenReturn(Optional.of(row));

        ProviderProfileRepository profiles = mock(ProviderProfileRepository.class);
        when(profiles.findByUser(any(User.class))).thenReturn(Optional.of(profile));

        ProviderTradeRepository trades = mock(ProviderTradeRepository.class);

        VerificationVaultService vault = mock(VerificationVaultService.class);
        when(vault.store(any(MultipartFile.class)))
                .thenReturn(new VerificationVaultService.StoredFile("uuid-key", "image/png", 9L, "sha256hash"));

        VerificationDocumentRepository documents = mock(VerificationDocumentRepository.class);
        when(documents.save(any(VerificationDocument.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        VerificationCheckRepository checks = mock(VerificationCheckRepository.class);
        DocumentPreCheckService preCheck = mock(DocumentPreCheckService.class);
        when(preCheck.preCheck(any())).thenReturn(
                new DocumentPreCheckService.PreCheckResult(
                        "PLUMBER_REGISTRATION", true, "Jane Doe", "PIRB 12345", "PIRB",
                        LocalDate.of(2030, 1, 31), true, null, new BigDecimal("0.9"),
                        "Plumber registration card.", "gemini", "v1"));
        when(preCheck.engineName()).thenReturn("TEST");
        DocumentPreCheckRunner preCheckRunner = mock(DocumentPreCheckRunner.class);

        PopiaConsentService consent = mock(PopiaConsentService.class);
        when(consent.hasActiveConsent(anyLong(), any())).thenReturn(true);
        SecurityAuditService audit = mock(SecurityAuditService.class);

        ProviderVerificationService svc = new ProviderVerificationService(
                profiles, trades, documents, checks, vault, preCheck, preCheckRunner, false, consent, audit);

        User me = mock(User.class);
        when(me.getId()).thenReturn(1L);
        when(me.getRole()).thenReturn(Role.PROVIDER);
        MultipartFile file = new MockMultipartFile("doc.png", "doc.png", "image/png", new byte[]{1, 2, 3});

        svc.upload(me, file, VerificationDocType.PLUMBER_REGISTRATION, Trade.PLUMBER,
                "PIRB 12345", null);

        /* The trade is NOT left VERIFIED (no auto-approval): it is re-opened for review. */
        assertEquals(TradeVerificationStatus.PENDING, row.getVerificationStatus());
        assertNull(row.getReviewNote());
        verify(trades).save(row);
    }

    /* ------------------------------------------------------------------ */
    /* Admin detail: trade=NULL docs don't NPE; latest check scoped to trade */
    /* ------------------------------------------------------------------ */

    @Test
    void adminDetailScopesLatestCheckToActiveTradeDocAndNeverNpeesOnAccountWideDocs()
            throws Exception {
        ProviderProfile profile = mock(ProviderProfile.class);
        User providerUser = mock(User.class);
        when(providerUser.getFullName()).thenReturn("Test Plumber");
        when(profile.getUser()).thenReturn(providerUser);

        ProviderTrade row = new ProviderTrade(profile, Trade.PLUMBER);
        row.setVerificationStatus(TradeVerificationStatus.PENDING);

        /* Account-wide GOV_ID doc (trade = NULL) with a LATER ANALYZED check that
         * must NOT leak into the Plumber trade drawer. */
        VerificationDocument govId = new VerificationDocument();
        setId(govId, 1L);
        govId.setDocType(VerificationDocType.GOV_ID);
        govId.setTrade(null);
        govId.setStatus(VerificationDocStatus.ACTIVE);
        govId.setSubmittedRegNumber(null);
        VerificationCheck govIdCheck = new VerificationCheck();
        setId(govIdCheck, 100L);
        govIdCheck.setDocument(govId);
        govIdCheck.setStatus(VerificationCheckStatus.ANALYZED);
        setCreatedAt(govIdCheck, Instant.now().plusSeconds(100));

        /* The Plumber trade doc with an earlier FAILED check. */
        VerificationDocument plumberDoc = new VerificationDocument();
        setId(plumberDoc, 2L);
        plumberDoc.setDocType(VerificationDocType.PLUMBER_REGISTRATION);
        plumberDoc.setTrade(Trade.PLUMBER);
        plumberDoc.setStatus(VerificationDocStatus.ACTIVE);
        plumberDoc.setSubmittedRegNumber("PIRB 12345");
        VerificationCheck plumberCheck = new VerificationCheck();
        setId(plumberCheck, 200L);
        plumberCheck.setDocument(plumberDoc);
        plumberCheck.setStatus(VerificationCheckStatus.FAILED);
        setCreatedAt(plumberCheck, Instant.now());

        /* A purged GOV_ID doc must not be presented as the active pre-check either. */
        VerificationDocument purgedGovId = new VerificationDocument();
        setId(purgedGovId, 3L);
        purgedGovId.setDocType(VerificationDocType.GOV_ID);
        purgedGovId.setTrade(null);
        purgedGovId.setStatus(VerificationDocStatus.PURGED);
        purgedGovId.setSubmittedRegNumber(null);

        List<VerificationDocument> docs = List.of(govId, plumberDoc, purgedGovId);

        VerificationDocumentRepository documents = mock(VerificationDocumentRepository.class);
        when(documents.findByProviderOrderByUploadedAtDescIdDesc(profile)).thenReturn(docs);
        when(documents.existsHashOnAnotherProvider(anyString(), anyLong())).thenReturn(false);

        ProviderTradeRepository trades = mock(ProviderTradeRepository.class);
        when(trades.findById(any(ProviderTradeId.class))).thenReturn(Optional.of(row));
        when(trades.existsVerifiedRegistrationForAnotherProvider(
                any(), anyString(), eq(TradeVerificationStatus.VERIFIED), anyLong())).thenReturn(false);

        VerificationCheckRepository checks = mock(VerificationCheckRepository.class);
        when(checks.findFirstByDocumentOrderByCreatedAtDescIdDesc(govId))
                .thenReturn(Optional.of(govIdCheck));
        when(checks.findFirstByDocumentOrderByCreatedAtDescIdDesc(plumberDoc))
                .thenReturn(Optional.of(plumberCheck));
        when(checks.findFirstByDocumentOrderByCreatedAtDescIdDesc(purgedGovId))
                .thenReturn(Optional.empty());

        VerificationVaultService vault = mock(VerificationVaultService.class);
        DocumentPreCheckService preCheck = mock(DocumentPreCheckService.class);
        DocumentPreCheckRunner preCheckRunner = mock(DocumentPreCheckRunner.class);

        PopiaConsentService consent = mock(PopiaConsentService.class);
        SecurityAuditService audit = mock(SecurityAuditService.class);

        ProviderVerificationService svc = new ProviderVerificationService(
                profiles(profile), trades, documents, checks, vault, preCheck, preCheckRunner, false, consent, audit);

        User admin = mock(User.class);
        when(admin.getRole()).thenReturn(Role.ADMIN);

        /* Must not throw, and must not NPE on the trade=NULL documents. */
        AdminVerificationDetail detail = assertDoesNotThrow(
                () -> svc.adminDetail(admin, 7L, Trade.PLUMBER));

        /* The drawer's pre-check reflects the PLUMBER trade doc's FAILED check,
         * never the purged or account-wide GOV_ID's ANALYZED check. */
        assertNotNull(detail.latestCheck());
        assertEquals("FAILED", detail.latestCheck().status());
        assertEquals(2L, detail.latestCheck().documentId());
        assertEquals("PIRB 12345", detail.submittedRegNumber());
    }

    /* ------------------------------------------------------------------ */
    /* Helpers */
    /* ------------------------------------------------------------------ */

    @SuppressWarnings("unchecked")
    private static ProviderProfileRepository profiles(ProviderProfile profile) {
        ProviderProfileRepository profiles = mock(ProviderProfileRepository.class);
        when(profiles.findByUser(any(User.class))).thenReturn(Optional.of(profile));
        return profiles;
    }

    private static void setId(Object entity, long id) throws Exception {
        Field field = entity.getClass().getDeclaredField("id");
        field.setAccessible(true);
        field.set(entity, id);
    }

    private static void setCreatedAt(VerificationCheck check, Instant instant) throws Exception {
        Field field = VerificationCheck.class.getDeclaredField("createdAt");
        field.setAccessible(true);
        field.set(check, instant);
    }
}
