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
import io.reflectoring.demo.provider.FavoriteProvider;
import io.reflectoring.demo.provider.FavoriteProviderRepository;
import io.reflectoring.demo.provider.ProviderProfile;
import io.reflectoring.demo.provider.ProviderProfileRepository;
import io.reflectoring.demo.provider.ProviderTrade;
import io.reflectoring.demo.provider.ProviderTradeRepository;
import io.reflectoring.demo.provider.Review;
import io.reflectoring.demo.provider.ReviewRepository;
import io.reflectoring.demo.storage.FileStorageService;
import io.reflectoring.demo.storage.PhotoStorageService;
import io.reflectoring.demo.verification.TradeVerificationStatus;
import io.reflectoring.demo.verification.VerificationCheck;
import io.reflectoring.demo.verification.VerificationCheckRepository;
import io.reflectoring.demo.verification.VerificationDocStatus;
import io.reflectoring.demo.verification.VerificationDocument;
import io.reflectoring.demo.verification.VerificationDocumentRepository;
import io.reflectoring.demo.verification.VerificationVaultService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * POPIA "right to erasure" implemented as irreversible in-place anonymization
 * plus deletion of all stored files and free-text PII.
 *
 * <p>Rather than hard-deleting the {@code users} row (which would break ~20
 * non-cascading V1 foreign keys and erase other people's chat, booking and
 * review history), this service keeps the relational skeleton, scrubs every
 * identifying field, withdraws consent, and deletes private files. The erased
 * email is unique and non-reversible, so any existing JWT immediately fails
 * {@code users.findByEmail(jwt.getSubject())} on the next request.</p>
 */
@Service
public class AccountDeletionService {

    private static final String ERASED_NAME = "Deleted user";
    private static final String ERASED_AREA = "Unknown";
    private static final String ERASED_DOCUMENT = "erased";
    private static final String ERASED_HASH = "0".repeat(64);
    private static final String ERASED_REASON = "Account erased at the user's request.";
    private static final Set<JobStatus> ACTIVE_JOB_STATUSES = Set.of(
            JobStatus.OPEN, JobStatus.QUOTED, JobStatus.BOOKED,
            JobStatus.ON_THE_WAY, JobStatus.IN_PROGRESS, JobStatus.DISPUTED);
    private static final Set<BookingStatus> ACTIVE_BOOKING_STATUSES = Set.of(
            BookingStatus.PENDING, BookingStatus.QUOTED, BookingStatus.ACCEPTED,
            BookingStatus.DISPUTED);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final ProviderProfileRepository profiles;
    private final ProviderTradeRepository trades;
    private final VerificationDocumentRepository documents;
    private final VerificationCheckRepository checks;
    private final VerificationVaultService vault;
    private final JobRepository jobs;
    private final JobPhotoRepository jobPhotos;
    private final PhotoStorageService photoStorage;
    private final FileStorageService fileStorage;
    private final BookingRepository bookings;
    private final MessageRepository messages;
    private final FavoriteProviderRepository favorites;
    private final ReviewRepository reviews;
    private final DisputeRepository disputes;
    private final NotificationRepository notifications;
    private final PopiaConsentRepository consents;
    private final SecurityAuditEventRepository auditEvents;
    private final SecurityAuditService audit;

    public AccountDeletionService(
            UserRepository users,
            PasswordEncoder passwordEncoder,
            ProviderProfileRepository profiles,
            ProviderTradeRepository trades,
            VerificationDocumentRepository documents,
            VerificationCheckRepository checks,
            VerificationVaultService vault,
            JobRepository jobs,
            JobPhotoRepository jobPhotos,
            PhotoStorageService photoStorage,
            FileStorageService fileStorage,
            BookingRepository bookings,
            MessageRepository messages,
            FavoriteProviderRepository favorites,
            ReviewRepository reviews,
            DisputeRepository disputes,
            NotificationRepository notifications,
            PopiaConsentRepository consents,
            SecurityAuditEventRepository auditEvents,
            SecurityAuditService audit) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.profiles = profiles;
        this.trades = trades;
        this.documents = documents;
        this.checks = checks;
        this.vault = vault;
        this.jobs = jobs;
        this.jobPhotos = jobPhotos;
        this.photoStorage = photoStorage;
        this.fileStorage = fileStorage;
        this.bookings = bookings;
        this.messages = messages;
        this.favorites = favorites;
        this.reviews = reviews;
        this.disputes = disputes;
        this.notifications = notifications;
        this.consents = consents;
        this.auditEvents = auditEvents;
        this.audit = audit;
    }

    @Transactional
    public void delete(User me) {
        if (me == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown user");
        }
        Long userId = me.getId();
        audit.record("ACCOUNT_DELETED", userId, me.getRole().name(),
                "user", userId, null);

        ProviderProfile profile = profiles.findByUser(me).orElse(null);
        if (profile != null) {
            anonymizeProvider(profile);
        }
        anonymizeCustomer(me, profile);
        withdrawConsents(me);
        anonymizeAuditActor(userId);
        anonymizeUser(me);
    }

    /* ------------------------------------------------------------------ */

    private void anonymizeProvider(ProviderProfile profile) {
        for (VerificationDocument document
                : documents.findByProviderOrderByUploadedAtDescIdDesc(profile)) {
            for (VerificationCheck check : checks.findByDocumentOrderByCreatedAtDescIdDesc(document)) {
                checks.delete(check);
            }
            if (document.getStatus() == VerificationDocStatus.ACTIVE) {
                safeVaultDelete(document.getStorageKey());
                document.setStatus(VerificationDocStatus.PURGED);
                document.setPurgedAt(Instant.now());
            }
            document.setOriginalFilename(ERASED_DOCUMENT);
            document.setSubmittedRegNumber(null);
            document.setSubmittedExpiresAt(null);
            document.setSha256Hash(ERASED_HASH);
            document.setStorageKey(ERASED_DOCUMENT + "-" + document.getId());
            document.setContentType("application/octet-stream");
            document.setSizeBytes(0L);
            documents.save(document);
        }

        for (ProviderTrade trade : profile.getProviderTradeRows()) {
            trade.setVerificationStatus(TradeVerificationStatus.UNVERIFIED);
            trade.setRegNumberNormalized(null);
            trade.setLicenseExpiresAt(null);
            trade.setReviewNote(null);
            trade.setVerifiedBy(null);
            trade.setVerifiedAt(null);
            trades.save(trade);
        }

        for (String key : List.copyOf(profile.getPortfolioPhotos())) {
            safePhotoDelete(key);
        }
        profile.getPortfolioPhotos().clear();
        profile.getQuoteTemplates().clear();
        profile.setArea(ERASED_AREA);
        profile.setBio(null);
        profile.setWhatsappNumber(null);
        profile.setYearsExperience(null);
        profile.setLocation(null, null);
        profile.setVerified(false);
        profile.setAvailability(AvailabilityStatus.OFF_DUTY);
        profiles.save(profile);

        for (FavoriteProvider favorite : favorites.findByProvider(profile)) {
            favorites.delete(favorite);
        }
        for (Review review : reviews.findByProviderOrderByCreatedAtDesc(profile)) {
            review.setComment(null);
            reviews.save(review);
        }
    }

    private void anonymizeCustomer(User me, ProviderProfile profile) {
        for (Job job : jobs.findByCustomerOrderByCreatedAtDesc(me)) {
            for (JobPhoto photo : jobPhotos.findByJobOrderByCreatedAtAscIdAsc(job)) {
                safePhotoDelete(photo.getStorageKey());
                jobPhotos.delete(photo);
            }
            for (String legacy : List.copyOf(job.getPhotos())) {
                fileStorage.deleteQuietly(legacy);
            }
            job.getPhotos().clear();

            if (ACTIVE_JOB_STATUSES.contains(job.getStatus())) {
                job.setStatus(JobStatus.CANCELLED);
            }
            job.setTitle("Removed job");
            job.setDescription("Job removed after the customer deleted their account.");
            job.setArea(ERASED_AREA);
            job.setStreetAddress(null);
            job.setLocation(null, null);
            jobs.save(job);

            for (Booking booking : bookings.findByJob(job)) {
                cancelAndScrubBooking(booking, "CUSTOMER");
            }
        }

        for (Booking booking : bookings.findByProviderOrderByCreatedAtDesc(profile)) {
            cancelAndScrubBooking(booking, "PROVIDER");
        }

        for (Message message : messages.findBySender(me)) {
            for (String attachment : List.copyOf(message.getAttachments())) {
                fileStorage.deleteQuietly(attachment);
            }
            message.getAttachments().clear();
            message.setBody(null);
            messages.save(message);
        }

        for (FavoriteProvider favorite : favorites.findByCustomerOrderByIdDesc(me)) {
            favorites.delete(favorite);
        }
        for (Review review : reviews.findByCustomer(me)) {
            review.setComment(null);
            reviews.save(review);
        }
        for (Dispute dispute : disputes.findByOpenedByOrResolvedBy(me, me)) {
            dispute.setReason(ERASED_REASON);
            dispute.setResolutionNote(null);
            disputes.save(dispute);
        }
        notifications.deleteByUser(me);
    }

    private void cancelAndScrubBooking(Booking booking, String actor) {
        for (String filename : List.copyOf(booking.getCompletionPhotos())) {
            fileStorage.deleteQuietly(filename);
        }
        booking.getCompletionPhotos().clear();
        if (ACTIVE_BOOKING_STATUSES.contains(booking.getStatus())) {
            booking.setStatus(BookingStatus.CANCELLED);
            booking.setCancelledBy(actor);
            booking.setCancelledAt(Instant.now());
        }
        booking.setMessage(null);
        booking.setAgreedPriceNote(null);
        booking.setPriceDeclineReason(null);
        booking.setCancellationReason(null);
        booking.setRescheduleNote(null);
        booking.setDisputeReason(null);
        booking.setCompletionPin(null);
        bookings.save(booking);
    }

    private void withdrawConsents(User me) {
        Instant now = Instant.now();
        for (PopiaConsent consent : consents.findByUserOrderByGrantedAtDesc(me)) {
            if (consent.isActive()) {
                consent.setStatus(PopiaConsent.ConsentStatus.WITHDRAWN);
                consent.setWithdrawnAt(now);
                consents.save(consent);
            }
        }
    }

    private void anonymizeAuditActor(Long userId) {
        for (SecurityAuditEvent event : auditEvents.findByActorId(userId)) {
            event.setActorId(null);
            event.setActorRole(null);
            event.setTargetEntityId(null);
            auditEvents.save(event);
        }
    }

    private void anonymizeUser(User me) {
        me.setEmail("deleted-" + me.getId() + "@erased.invalid");
        me.setFullName(ERASED_NAME);
        /* A fresh random password nobody knows; the old hash is discarded. */
        me.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
        me.setRole(Role.CUSTOMER);
        users.save(me);
    }

    private void safeVaultDelete(String storageKey) {
        try {
            vault.delete(storageKey);
        } catch (RuntimeException ignored) {
            /* A missing/invalid key must not block erasure. */
        }
    }

    private void safePhotoDelete(String storageKey) {
        try {
            photoStorage.delete(storageKey);
        } catch (RuntimeException ignored) {
            /* A missing/invalid key must not block erasure. */
        }
    }
}
