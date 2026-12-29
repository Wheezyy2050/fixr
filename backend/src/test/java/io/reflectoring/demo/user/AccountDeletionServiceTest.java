package io.reflectoring.demo.user;

import io.reflectoring.demo.audit.SecurityAuditEvent;
import io.reflectoring.demo.audit.SecurityAuditEventRepository;
import io.reflectoring.demo.audit.SecurityAuditService;
import io.reflectoring.demo.booking.Booking;
import io.reflectoring.demo.booking.BookingRepository;
import io.reflectoring.demo.booking.BookingStatus;
import io.reflectoring.demo.chat.Message;
import io.reflectoring.demo.chat.MessageRepository;
import io.reflectoring.demo.consent.PopiaConsent;
import io.reflectoring.demo.consent.PopiaConsentRepository;
import io.reflectoring.demo.dispute.Dispute;
import io.reflectoring.demo.dispute.DisputeRepository;
import io.reflectoring.demo.job.Job;
import io.reflectoring.demo.job.JobRepository;
import io.reflectoring.demo.job.JobStatus;
import io.reflectoring.demo.notification.NotificationRepository;
import io.reflectoring.demo.photo.JobPhoto;
import io.reflectoring.demo.photo.JobPhotoRepository;
import io.reflectoring.demo.provider.AvailabilityStatus;
import io.reflectoring.demo.provider.FavoriteProviderRepository;
import io.reflectoring.demo.provider.ProviderProfile;
import io.reflectoring.demo.provider.ProviderProfileRepository;
import io.reflectoring.demo.provider.ProviderTrade;
import io.reflectoring.demo.provider.ProviderTradeRepository;
import io.reflectoring.demo.provider.ReviewRepository;
import io.reflectoring.demo.provider.Trade;
import io.reflectoring.demo.storage.FileStorageService;
import io.reflectoring.demo.storage.PhotoStorageService;
import io.reflectoring.demo.verification.TradeVerificationStatus;
import io.reflectoring.demo.verification.VerificationCheck;
import io.reflectoring.demo.verification.VerificationCheckRepository;
import io.reflectoring.demo.verification.VerificationDocStatus;
import io.reflectoring.demo.verification.VerificationDocument;
import io.reflectoring.demo.verification.VerificationDocumentRepository;
import io.reflectoring.demo.verification.VerificationVaultService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** Pure unit test for POPIA account erasure. No database or Spring context. */
class AccountDeletionServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final ProviderProfileRepository profiles = mock(ProviderProfileRepository.class);
    private final ProviderTradeRepository trades = mock(ProviderTradeRepository.class);
    private final VerificationDocumentRepository documents = mock(VerificationDocumentRepository.class);
    private final VerificationCheckRepository checks = mock(VerificationCheckRepository.class);
    private final VerificationVaultService vault = mock(VerificationVaultService.class);
    private final JobRepository jobs = mock(JobRepository.class);
    private final JobPhotoRepository jobPhotos = mock(JobPhotoRepository.class);
    private final PhotoStorageService photoStorage = mock(PhotoStorageService.class);
    private final FileStorageService fileStorage = mock(FileStorageService.class);
    private final BookingRepository bookings = mock(BookingRepository.class);
    private final MessageRepository messages = mock(MessageRepository.class);
    private final FavoriteProviderRepository favorites = mock(FavoriteProviderRepository.class);
    private final ReviewRepository reviews = mock(ReviewRepository.class);
    private final DisputeRepository disputes = mock(DisputeRepository.class);
    private final NotificationRepository notifications = mock(NotificationRepository.class);
    private final PopiaConsentRepository consents = mock(PopiaConsentRepository.class);
    private final SecurityAuditEventRepository auditEvents = mock(SecurityAuditEventRepository.class);
    private final SecurityAuditService audit = mock(SecurityAuditService.class);

    private AccountDeletionService service;
    private final User user = new User();

    @BeforeEach
    void setUp() throws Exception {
        service = new AccountDeletionService(users, encoder, profiles, trades, documents,
                checks, vault, jobs, jobPhotos, photoStorage, fileStorage, bookings, messages,
                favorites, reviews, disputes, notifications, consents, auditEvents, audit);
        setId(user, 42L);
        user.setEmail("pro@example.com");
        user.setFullName("Pro Seven");
        user.setPasswordHash("old-hash");
        user.setRole(Role.PROVIDER);
        when(encoder.encode(anyString())).thenReturn("unknown-random-hash");
    }

    @Test
    void anonymizesUserAndRevokesJwtSubject() {
        when(profiles.findByUser(user)).thenReturn(Optional.empty());

        service.delete(user);

        assertEquals("deleted-42@erased.invalid", user.getEmail());
        assertEquals("Deleted user", user.getFullName());
        assertEquals("unknown-random-hash", user.getPasswordHash());
        assertEquals(Role.CUSTOMER, user.getRole());
        verify(users).save(user);
        verify(audit).record("ACCOUNT_DELETED", 42L, "PROVIDER", "user", 42L, null);
    }

    @Test
    void purgesVaultFilesChecksAndProviderCredentials() throws Exception {
        // Reflection helper for entity ids is declared with throws Exception.
        ProviderProfile profile = new ProviderProfile();
        setId(profile, 9L);
        profile.setUser(user);
        profile.setTrade(Trade.PLUMBER);
        profile.setArea("Sandton");
        profile.setBio("Master plumber, call me");
        profile.setWhatsappNumber("27821234567");
        profile.setLocation(-26.1, 28.05);
        profile.setVerified(true);
        profile.getPortfolioPhotos().add("portfolio.jpg");

        ProviderTrade trade = new ProviderTrade(profile, Trade.PLUMBER);
        trade.setVerificationStatus(TradeVerificationStatus.VERIFIED);
        trade.setRegNumberNormalized("PIRB-123");
        trade.setLicenseExpiresAt(LocalDate.now().plusYears(1));
        trade.setReviewNote("Reviewed OK");
        trade.setVerifiedAt(Instant.now());
        profile.getProviderTradeRows().add(trade);

        VerificationDocument doc = new VerificationDocument();
        setId(doc, 17L);
        doc.setProvider(profile);
        doc.setTrade(Trade.PLUMBER);
        doc.setStatus(VerificationDocStatus.ACTIVE);
        doc.setStorageKey("uuid.jpg");
        doc.setOriginalFilename("my-id.pdf");
        doc.setSubmittedRegNumber("PIRB-123");
        doc.setSubmittedExpiresAt(LocalDate.now().plusMonths(3));
        doc.setSha256Hash("a".repeat(64));
        doc.setSizeBytes(1234L);
        VerificationCheck check = new VerificationCheck();
        setId(check, 3L);
        check.setDocument(doc);

        when(profiles.findByUser(user)).thenReturn(Optional.of(profile));
        when(documents.findByProviderOrderByUploadedAtDescIdDesc(profile)).thenReturn(List.of(doc));
        when(checks.findByDocumentOrderByCreatedAtDescIdDesc(doc)).thenReturn(List.of(check));

        service.delete(user);

        verify(vault).delete("uuid.jpg");
        verify(checks).delete(check);
        assertEquals(VerificationDocStatus.PURGED, doc.getStatus());
        assertNotNull(doc.getPurgedAt());
        assertEquals("erased", doc.getOriginalFilename());
        assertNull(doc.getSubmittedRegNumber());
        assertNull(doc.getSubmittedExpiresAt());
        assertEquals("0".repeat(64), doc.getSha256Hash());
        assertEquals(0L, doc.getSizeBytes());

        assertEquals(TradeVerificationStatus.UNVERIFIED, trade.getVerificationStatus());
        assertNull(trade.getRegNumberNormalized());
        assertNull(trade.getLicenseExpiresAt());
        assertNull(trade.getReviewNote());
        assertNull(trade.getVerifiedAt());

        assertEquals("Unknown", profile.getArea());
        assertNull(profile.getBio());
        assertNull(profile.getWhatsappNumber());
        assertFalse(profile.hasLocation());
        assertFalse(profile.isVerified());
        assertEquals(AvailabilityStatus.OFF_DUTY, profile.getAvailability());
        assertTrue(profile.getPortfolioPhotos().isEmpty());
        verify(photoStorage).delete("portfolio.jpg");
    }

    @Test
    void scrubsJobsBookingsMessagesConsentsAndAudit() throws Exception {
        Job job = new Job();
        setId(job, 5L);
        job.setCustomer(user);
        job.setTrade(Trade.PLUMBER);
        job.setTitle("Leaking geyser at Home");
        job.setDescription("Private address details");
        job.setArea("Midrand");
        job.setStreetAddress("12 Secret Lane");
        job.setLocation(-26.0, 28.0);
        job.setStatus(JobStatus.BOOKED);
        job.getPhotos().add("legacy.jpg");

        JobPhoto photo = new JobPhoto();
        photo.setStorageKey("photo.jpg");
        Booking booking = new Booking();
        setId(booking, 8L);
        booking.setJob(job);
        booking.setStatus(BookingStatus.ACCEPTED);
        booking.setMessage("My phone is 082...");
        booking.setCompletionPin("1234");
        booking.setDisputeReason("Private details");
        booking.getCompletionPhotos().add("complete.jpg");

        Message message = new Message();
        setId(message, 11L);
        message.setSender(user);
        message.setBody("Here is my ID number");
        message.getAttachments().add("chat.jpg");

        PopiaConsent consent = new PopiaConsent();
        consent.setUser(user);
        consent.setStatus(PopiaConsent.ConsentStatus.GRANTED);
        consent.setGrantedAt(Instant.now());

        SecurityAuditEvent event = new SecurityAuditEvent();
        event.setActorId(42L);
        event.setActorRole("PROVIDER");
        event.setTargetEntityId(99L);

        when(profiles.findByUser(user)).thenReturn(Optional.empty());
        when(jobs.findByCustomerOrderByCreatedAtDesc(user)).thenReturn(List.of(job));
        when(jobPhotos.findByJobOrderByCreatedAtAscIdAsc(job)).thenReturn(List.of(photo));
        when(bookings.findByJob(job)).thenReturn(List.of(booking));
        when(messages.findBySender(user)).thenReturn(List.of(message));
        when(consents.findByUserOrderByGrantedAtDesc(user)).thenReturn(List.of(consent));
        when(auditEvents.findByActorId(42L)).thenReturn(List.of(event));

        service.delete(user);

        assertEquals(JobStatus.CANCELLED, job.getStatus());
        assertEquals("Removed job", job.getTitle());
        assertEquals("Unknown", job.getArea());
        assertNull(job.getStreetAddress());
        assertNull(job.getLatitude());
        assertNull(job.getLongitude());
        assertTrue(job.getPhotos().isEmpty());
        verify(photoStorage).delete("photo.jpg");
        verify(fileStorage).deleteQuietly("legacy.jpg");

        assertEquals(BookingStatus.CANCELLED, booking.getStatus());
        assertEquals("CUSTOMER", booking.getCancelledBy());
        assertNull(booking.getMessage());
        assertNull(booking.getCompletionPin());
        assertNull(booking.getDisputeReason());
        assertTrue(booking.getCompletionPhotos().isEmpty());
        verify(fileStorage).deleteQuietly("complete.jpg");

        assertNull(message.getBody());
        assertTrue(message.getAttachments().isEmpty());
        verify(fileStorage).deleteQuietly("chat.jpg");

        assertFalse(consent.isActive());
        assertEquals(PopiaConsent.ConsentStatus.WITHDRAWN, consent.getStatus());
        assertNotNull(consent.getWithdrawnAt());

        assertNull(event.getActorId());
        assertNull(event.getActorRole());
        assertNull(event.getTargetEntityId());
        verify(notifications).deleteByUser(user);
        verify(favorites, never()).delete(any());
        verify(disputes, never()).save(any());
    }

    private static void setId(Object entity, long id) throws Exception {
        java.lang.reflect.Field field = entity.getClass().getDeclaredField("id");
        field.setAccessible(true);
        field.set(entity, id);
    }
}
