package io.reflectoring.demo.booking;

import io.reflectoring.demo.job.Job;
import io.reflectoring.demo.job.JobRepository;
import io.reflectoring.demo.job.JobStatus;
import io.reflectoring.demo.notification.NotificationService;
import io.reflectoring.demo.provider.ProviderProfile;
import io.reflectoring.demo.provider.ProviderProfileRepository;
import io.reflectoring.demo.provider.Trade;
import io.reflectoring.demo.storage.FileStorageService;
import io.reflectoring.demo.user.User;
import jakarta.persistence.EntityManager;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.multipart.MultipartFile;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;

@Service
public class BookingService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final BookingRepository bookings;
    private final JobRepository jobs;
    private final ProviderProfileRepository profiles;
    private final FileStorageService storage;
    private final EntityManager entityManager;
    private final NotificationService notifications;

    public BookingService(BookingRepository bookings, JobRepository jobs,
                          ProviderProfileRepository profiles, FileStorageService storage,
                          EntityManager entityManager, NotificationService notifications) {
        this.bookings = bookings;
        this.jobs = jobs;
        this.profiles = profiles;
        this.storage = storage;
        this.entityManager = entityManager;
        this.notifications = notifications;
    }

    @Transactional
    public Booking create(User customer, BookingRequest request) {
        Job job = jobs.findById(request.jobId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found"));

        if (!job.getCustomer().getId().equals(customer.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only book for your own jobs");
        }
        if (job.getStatus() != JobStatus.OPEN) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Job is not open");
        }

        ProviderProfile provider = profiles.findById(request.providerId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Provider not found"));

        if (!provider.offers(job.getTrade())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Provider's trade does not match the job");
        }
        if (bookings.existsByJobAndProviderAndStatusIn(job, provider,
                List.of(BookingStatus.PENDING, BookingStatus.ACCEPTED))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "You already sent a request to this provider for this job");
        }

        Booking booking = new Booking();
        booking.setJob(job);
        booking.setProvider(provider);
        booking.setMessage(request.message() == null ? null : request.message().trim());
        booking.setIncludedItems(QuoteScope.normalize(request.includedItems(), "Included"));
        booking.setExcludedItems(QuoteScope.normalize(request.excludedItems(), "Not included"));
        booking.setEstimatedDurationMinutes(QuoteScope.duration(request.estimatedDurationMinutes()));
        Booking saved = bookings.save(booking);
        /* Direct request: notify only the targeted provider's user account. */
        notifyProvider(booking, "New booking request",
                "You have a new booking request for " + job.getTitle() + ".");
        return saved;
    }

    /*
     * A provider takes an OPEN job from the open-jobs board. The job row is
     * locked first, so two providers racing to accept the same job cannot both
     * win: the second sees a non-OPEN job and gets a 409.
     */
    @Transactional
    public Booking applyToOpenJob(User providerUser, OpenJobApplyRequest request) {
        ProviderProfile me = profiles.findByUser(providerUser)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Create a provider profile first"));

        Job job = jobs.findByIdForUpdate(request.jobId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found"));

        if (job.getCustomer().getId().equals(providerUser.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You cannot apply to your own job");
        }
        /* An open job may only be claimed or quoted by a provider who works in its trade. */
        if (!me.offers(job.getTrade())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "This job requires a " + tradeName(job.getTrade()));
        }
        if (job.getStatus() != JobStatus.OPEN) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This job was already claimed by another provider or is no longer open");
        }
        requireTradeReady(me, job.getTrade());
        if (bookings.existsByJobAndProviderAndStatusIn(job, me,
                List.of(BookingStatus.PENDING, BookingStatus.QUOTED, BookingStatus.ACCEPTED))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "You already applied to this job");
        }

        Booking booking = new Booking();
        booking.setJob(job);
        booking.setProvider(me);
        booking.setMessage(request.message() == null ? null : request.message().trim());

        if (request.mode() == OpenJobApplyRequest.ApplyMode.ACCEPT) {
            job.setStatus(JobStatus.BOOKED);
            jobs.save(job);
            booking.setStatus(BookingStatus.ACCEPTED);
            ensureCompletionPin(booking);
        } else {
            if (request.callOutFee() == null || request.labor() == null || request.parts() == null
                    || request.eta() == null || request.eta().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Add a call-out fee, labor, parts and an ETA to send a quote");
            }
            booking.setCallOutFee(request.callOutFee());
            booking.setLabor(request.labor());
            booking.setParts(request.parts());
            booking.setEta(request.eta().trim());
            booking.setEtaUpdatedAt(Instant.now());
            booking.setIncludedItems(QuoteScope.normalize(request.includedItems(), "Included"));
            booking.setExcludedItems(QuoteScope.normalize(request.excludedItems(), "Not included"));
            booking.setEstimatedDurationMinutes(QuoteScope.duration(request.estimatedDurationMinutes()));
            booking.setStatus(BookingStatus.QUOTED);
            job.setStatus(JobStatus.QUOTED);
            jobs.save(job);
        }
        Booking saved = bookings.save(booking);
        /* Provider-triggered: only the customer is notified, never the provider. */
        if (request.mode() == OpenJobApplyRequest.ApplyMode.ACCEPT) {
            notifyCustomer(booking, "Provider accepted your job",
                    "Your provider accepted " + booking.getJob().getTitle() + ".");
        } else {
            notifyCustomer(booking, "Quote received",
                    "Your provider sent a quote for " + booking.getJob().getTitle() + ".");
        }
        return saved;
    }

    @Transactional
    public Booking respond(User providerUser, Long bookingId, boolean accept) {
        ProviderProfile me = profiles.findByUser(providerUser)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Create a provider profile first"));

        Booking booking = bookings.findByIdForUpdate(bookingId)
                .filter(b -> b.getProvider().getId().equals(me.getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));

        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Booking is already " + booking.getStatus());
        }

        if (accept) {
            requireTradeReady(me, booking.getJob().getTrade());
            Job job = jobs.findByIdForUpdate(booking.getJob().getId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found"));
            /* The lock may be acquired after another provider committed a claim. */
            entityManager.refresh(job);
            if (job.getStatus() != JobStatus.OPEN) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "This job was already claimed by another provider");
            }
            job.setStatus(JobStatus.BOOKED);
            jobs.save(job);
            booking.setJob(job);
            booking.setStatus(BookingStatus.ACCEPTED);
            ensureCompletionPin(booking);
        } else {
            booking.setStatus(BookingStatus.DECLINED);
        }
        Booking saved = bookings.save(booking);
        /* Provider-triggered: only the customer is notified, never the provider. */
        if (accept) {
            notifyCustomer(booking, "Provider accepted your job",
                    "Your provider accepted " + booking.getJob().getTitle() + ".");
        } else {
            notifyCustomer(booking, "Request declined",
                    "Your provider declined " + booking.getJob().getTitle() + ".");
        }
        return saved;
    }

    public List<Booking> forCustomer(User customer) {
        return bookings.findByJobCustomerOrderByCreatedAtDesc(customer);
    }

    public List<Booking> forProvider(User providerUser) {
        return profiles.findByUser(providerUser)
                .map(bookings::findByProviderOrderByCreatedAtDesc)
                .orElse(List.of());
    }

    @Transactional
    public Booking setPrice(User providerUser, Long bookingId, SetPriceRequest request) {
        ProviderProfile me = profiles.findByUser(providerUser)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Create a provider profile first"));
        Booking booking = bookings.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));
        if (!booking.getProvider().getId().equals(me.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the assigned provider can set this price");
        }

        if (booking.getJob().getStatus() == JobStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The price is locked after job completion");
        }
        boolean activeBooking = booking.getStatus() == BookingStatus.PENDING
                || booking.getStatus() == BookingStatus.ACCEPTED;
        boolean activeJob = booking.getJob().getStatus() == JobStatus.OPEN
                || booking.getJob().getStatus() == JobStatus.BOOKED
                || booking.getJob().getStatus() == JobStatus.ON_THE_WAY
                || booking.getJob().getStatus() == JobStatus.IN_PROGRESS;
        if (!activeBooking || !activeJob) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Price can only be changed on an active booking");
        }

        java.math.BigDecimal price = request.price();
        if (price == null || price.signum() <= 0 || price.compareTo(new java.math.BigDecimal("9999999999.99")) > 0
                || price.stripTrailingZeros().scale() > 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Enter a positive price with no more than two decimal places");
        }
        String note = request.note() == null ? null : request.note().trim();
        if (note != null && note.length() > 200) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The price note must be 200 characters or fewer");
        }

        boolean priceWasSet = booking.getAgreedPrice() != null;
        booking.setAgreedPrice(price.setScale(2, java.math.RoundingMode.UNNECESSARY));
        booking.setAgreedPriceNote(note == null || note.isBlank() ? null : note);
        /* A new or changed price always awaits a fresh customer decision. */
        booking.setAgreedPriceStatus(AgreedPriceStatus.PENDING);
        booking.setPriceDeclineReason(null);
        booking.setPriceRespondedAt(null);
        String formattedPrice = formatRand(booking.getAgreedPrice());
        String providerName = providerDisplayName(booking);
        notifyCustomer(booking, priceWasSet ? "Price updated" : "Agreed price set",
                priceWasSet
                        ? providerName + " updated the quote to " + formattedPrice + " for "
                                + booking.getJob().getTitle() + ". Open to agree or decline."
                        : providerName + " set a quote of " + formattedPrice + " for "
                                + booking.getJob().getTitle() + ". Open to agree or decline.");
        return bookings.save(booking);
    }

    @Transactional
    public Booking approvePrice(User customer, Long bookingId) {
        Booking booking = ownedPricedBookingForCustomer(customer, bookingId);
        booking.setAgreedPriceStatus(AgreedPriceStatus.APPROVED);
        booking.setPriceDeclineReason(null);
        booking.setPriceRespondedAt(Instant.now());
        Booking saved = bookings.save(booking);
        /* Customer-triggered: only the provider is notified, never the customer. */
        notifyProvider(booking, "Price approved",
                customerDisplayName(booking) + " agreed to " + formatRand(booking.getAgreedPrice())
                        + " for " + booking.getJob().getTitle() + ".");
        return saved;
    }

    @Transactional
    public Booking declinePrice(User customer, Long bookingId, String reason) {
        String declineReason = reason == null ? null : reason.trim();
        if (declineReason != null && declineReason.length() > 300) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The decline reason must be 300 characters or fewer");
        }
        Booking booking = ownedPricedBookingForCustomer(customer, bookingId);
        booking.setAgreedPriceStatus(AgreedPriceStatus.DECLINED);
        booking.setPriceDeclineReason(declineReason == null || declineReason.isBlank() ? null : declineReason);
        booking.setPriceRespondedAt(Instant.now());
        Booking saved = bookings.save(booking);
        /* Customer-triggered: only the provider is notified, never the customer. */
        String message = customerDisplayName(booking) + " declined " + formatRand(booking.getAgreedPrice())
                + " for " + booking.getJob().getTitle() + ".";
        if (booking.getPriceDeclineReason() != null) {
            message += " Reason: " + booking.getPriceDeclineReason();
        }
        notifyProvider(booking, "Price declined", message);
        return saved;
    }

    /*
     * Approve/decline are strictly the owning customer's decision: a missing
     * booking is 404, any other user is 403, an unpriced booking is 400 and a
     * completed/cancelled one is locked with 409.
     */
    private Booking ownedPricedBookingForCustomer(User customer, Long bookingId) {
        Booking booking = bookings.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));
        if (booking.getJob() == null || booking.getJob().getCustomer() == null
                || customer == null || customer.getId() == null
                || !booking.getJob().getCustomer().getId().equals(customer.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the customer can respond to this price");
        }
        if (booking.getAgreedPrice() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No price has been set yet");
        }
        if (booking.getStatus() == BookingStatus.CANCELLED
                || booking.getJob().getStatus() == JobStatus.COMPLETED
                || booking.getJob().getStatus() == JobStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This price can no longer be changed");
        }
        return booking;
    }

    private static String providerDisplayName(Booking booking) {
        User providerUser = providerUserOf(booking);
        String name = providerUser == null ? null : providerUser.getFullName();
        return name == null || name.isBlank() ? "Your provider" : name.trim();
    }

    private static String customerDisplayName(Booking booking) {
        User customer = booking.getJob() == null ? null : booking.getJob().getCustomer();
        String name = customer == null ? null : customer.getFullName();
        return name == null || name.isBlank() ? "The customer" : name.trim();
    }

    @Transactional
    public Booking quote(User providerUser, Long bookingId, QuoteRequest request) {
        Booking booking = ownedByProvider(providerUser, bookingId);
        ProviderProfile me = profiles.findByUser(providerUser)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Create a provider profile first"));
        requireTradeReady(me, booking.getJob().getTrade());
        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Booking is not awaiting a quote");
        }
        booking.setCallOutFee(request.callOutFee());
        booking.setLabor(request.labor());
        booking.setParts(request.parts());
        booking.setEta(request.eta().trim());
        booking.setEtaUpdatedAt(Instant.now());
        booking.setIncludedItems(QuoteScope.normalize(request.includedItems(), "Included"));
        booking.setExcludedItems(QuoteScope.normalize(request.excludedItems(), "Not included"));
        booking.setEstimatedDurationMinutes(QuoteScope.duration(request.estimatedDurationMinutes()));
        booking.setStatus(BookingStatus.QUOTED);
        booking.getJob().setStatus(JobStatus.QUOTED);
        jobs.save(booking.getJob());
        Booking saved = bookings.save(booking);
        notifyCustomer(booking, "Quote received",
                "Your provider sent a quote for " + booking.getJob().getTitle() + ".");
        return saved;
    }

    @Transactional
    public Booking acceptQuote(User customer, Long bookingId) {
        Booking booking = ownedByCustomer(customer, bookingId);
        if (booking.getStatus() != BookingStatus.QUOTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No quote is waiting for acceptance");
        }
        booking.setStatus(BookingStatus.ACCEPTED);
        booking.getJob().setStatus(JobStatus.BOOKED);
        ensureCompletionPin(booking);
        jobs.save(booking.getJob());
        Booking saved = bookings.save(booking);
        /* Customer-triggered: only the targeted provider's user is notified. */
        notifyProvider(booking, "Quote accepted",
                "The customer accepted your quote for " + booking.getJob().getTitle() + ".");
        return saved;
    }

    @Transactional
    public Booking declineQuote(User customer, Long bookingId) {
        Booking booking = ownedByCustomer(customer, bookingId);
        if (booking.getStatus() != BookingStatus.QUOTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No quote is waiting for decline");
        }
        booking.setStatus(BookingStatus.DECLINED);
        booking.getJob().setStatus(JobStatus.OPEN);
        jobs.save(booking.getJob());
        Booking saved = bookings.save(booking);
        notifyProvider(booking, "Quote declined",
                "The customer declined your quote for " + booking.getJob().getTitle() + ".");
        return saved;
    }

    @Transactional
    public Booking updateStatus(User providerUser, Long bookingId, JobStatus status, String eta) {
        Booking booking = ownedByProvider(providerUser, bookingId);
        if (booking.getStatus() != BookingStatus.ACCEPTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Booking is not accepted");
        }
        if (status != JobStatus.ON_THE_WAY && status != JobStatus.IN_PROGRESS && status != JobStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported booking status");
        }
        if (status == JobStatus.ON_THE_WAY || status == JobStatus.IN_PROGRESS) {
            ensureCompletionPin(booking);
        }
        if (status == JobStatus.COMPLETED && booking.getCompletionPhotos().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Add completion photos or use the completion form with the customer PIN");
        }
        if (eta != null && !eta.isBlank()) {
            booking.setEta(eta.trim());
            booking.setEtaUpdatedAt(Instant.now());
        }
        if (status == JobStatus.COMPLETED) {
            booking.setCompletionPin(null);
        }
        booking.getJob().setStatus(status);
        jobs.save(booking.getJob());
        notifyStatus(booking, status, eta);
        return bookings.save(booking);
    }

    @Transactional
    public Booking complete(User providerUser, Long bookingId, String pin, List<MultipartFile> photos) {
        Booking booking = ownedByProvider(providerUser, bookingId);
        boolean pinGiven = pin != null && !pin.isBlank();
        if (pinGiven) {
            String expected = booking.getCompletionPin();
            if (expected != null && !expected.isBlank() && !expected.equals(pin.trim())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "That PIN does not match the one on the customer's job card");
            }
            booking.setCompletionPin(pin.trim());
        }
        if (photos != null && !photos.isEmpty()) {
            if (booking.getCompletionPhotos().size() + photos.size() > 3) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "A completion can have at most 3 photos");
            }
            booking.getCompletionPhotos().addAll(storage.storeAll(photos));
        }
        if (!pinGiven && booking.getCompletionPhotos().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Add completion photos or a customer confirmation PIN");
        }
        booking.setCompletionPin(null);
        booking.getJob().setStatus(JobStatus.COMPLETED);
        jobs.save(booking.getJob());
        notifyStatus(booking, JobStatus.COMPLETED, null);
        /* Clear stale provider workflow notifications for this completed job.
         * Review/Verified Pro notifications and the customer's completion
         * notification are left untouched. */
        notifications.clearWorkflowNotificationsFor(providerUser, booking.getJob());
        return bookings.save(booking);
    }

    @Transactional
    public Booking cancel(User user, Long bookingId, String reason) {
        Booking booking = ownedByUser(user, bookingId);
        if (booking.getStatus() == BookingStatus.DECLINED || booking.getStatus() == BookingStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Booking cannot be cancelled");
        }
        boolean actorIsCustomer = booking.getJob().getCustomer().getId().equals(user.getId());
        booking.setStatus(BookingStatus.CANCELLED);
        booking.setCancellationReason(reason.trim());
        booking.setCancelledAt(Instant.now());
        booking.getJob().setStatus(JobStatus.CANCELLED);
        jobs.save(booking.getJob());
        Booking saved = bookings.save(booking);
        /* Notify only the other party, never the user who cancelled. */
        if (actorIsCustomer) {
            notifyProvider(booking, "Booking cancelled",
                    "The customer cancelled " + booking.getJob().getTitle() + ".");
        } else {
            notifyCustomer(booking, "Booking cancelled",
                    "Your provider cancelled " + booking.getJob().getTitle() + ".");
        }
        return saved;
    }

    /*
     * A provider can release (withdraw from) their own active booking when the
     * customer hasn't responded. The booking is cancelled (never hard-deleted)
     * and the parent job is reopened to OPEN when no other active booking
     * remains, so other matching pros can pick it up. Only the customer is
     * notified — never the releasing provider.
     */
    @Transactional
    public Booking release(User providerUser, Long bookingId, String reason) {
        ProviderProfile me = profiles.findByUser(providerUser)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Create a provider profile first"));

        Booking booking = bookings.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));
        if (!booking.getProvider().getId().equals(me.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not your booking");
        }

        if (booking.getStatus() == BookingStatus.CANCELLED
                || booking.getStatus() == BookingStatus.DECLINED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This booking cannot be released.");
        }
        if (booking.getJob().getStatus() == JobStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A completed job cannot be released.");
        }
        boolean active = booking.getStatus() == BookingStatus.PENDING
                || booking.getStatus() == BookingStatus.QUOTED
                || booking.getStatus() == BookingStatus.ACCEPTED;
        if (!active) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This booking is not active.");
        }

        Job job = booking.getJob();
        booking.setStatus(BookingStatus.CANCELLED);
        booking.setCancellationReason(reason == null ? null : reason.trim());
        booking.setCancelledAt(Instant.now());

        /* Reopen the parent job when no other active booking remains on it. */
        boolean otherActive = bookings.existsByJobAndStatusIn(job,
                List.of(BookingStatus.PENDING, BookingStatus.QUOTED, BookingStatus.ACCEPTED));
        if (!otherActive) {
            job.setStatus(JobStatus.OPEN);
            jobs.save(job);
        }

        Booking saved = bookings.save(booking);

        /* Customer-only notification: the provider who released is never notified. */
        String providerName = providerDisplayName(booking);
        String releaseReason = reason == null || reason.isBlank() ? "no response yet" : reason.trim();
        notifyCustomer(booking,
                providerName + " released " + job.getTitle(),
                providerName + " released " + job.getTitle() + " — " + releaseReason
                        + ". Your job is open again.");

        return saved;
    }

    @Transactional
    public Booking reopen(User customer, Long bookingId) {
        Booking booking = ownedByCustomer(customer, bookingId);
        if (booking.getStatus() != BookingStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only cancelled bookings can reopen");
        }
        booking.setStatus(BookingStatus.PENDING);
        booking.setCancellationReason(null);
        booking.setCancelledAt(null);
        booking.getJob().setStatus(JobStatus.OPEN);
        jobs.save(booking.getJob());
        return bookings.save(booking);
    }

    @Transactional
    public Booking dispute(User customer, Long bookingId, String reason) {
        Booking booking = ownedByCustomer(customer, bookingId);
        String disputeReason = reason == null ? "" : reason.trim();
        if (disputeReason.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Add a dispute reason");
        }
        if (disputeReason.length() > 1000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The reason must be no more than 1000 characters");
        }
        if (booking.getJob().getStatus() == JobStatus.CANCELLED
                || booking.getJob().getStatus() == JobStatus.DISPUTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This booking is already cancelled or disputed");
        }
        booking.setStatus(BookingStatus.DISPUTED);
        booking.setDisputeReason(disputeReason);
        booking.setDisputedAt(Instant.now());
        booking.getJob().setStatus(JobStatus.DISPUTED);
        jobs.save(booking.getJob());
        return bookings.save(booking);
    }

    private void notifyStatus(Booking booking, JobStatus status, String eta) {
        String title;
        String message;
        switch (status) {
            case ON_THE_WAY -> {
                title = "Provider on the way";
                message = "Your provider is on the way for " + booking.getJob().getTitle() + ".";
                if (eta != null && !eta.isBlank()) message += " ETA: " + eta.trim() + ".";
                message += agreedPriceSuffix(booking, false);
            }
            case IN_PROGRESS -> {
                title = "Work started";
                message = "Work has started on " + booking.getJob().getTitle() + "."
                        + agreedPriceSuffix(booking, false);
            }
            case COMPLETED -> {
                title = "Job completed";
                message = booking.getJob().getTitle() + " has been marked completed."
                        + agreedPriceSuffix(booking, true);
            }
            default -> { return; }
        }
        notifyCustomer(booking, title, message);
    }

    /* Status notes keep the current agreed price visible when one is set (never the PIN). */
    private static String agreedPriceSuffix(Booking booking, boolean completed) {
        if (booking.getAgreedPrice() == null) return "";
        return " " + (completed ? "Final price: " : "Agreed price: ") + formatRand(booking.getAgreedPrice()) + ".";
    }

    /*
     * Customer notifications always go to job.customer (a User), never to the
     * provider profile or its user — and never back to the provider actor.
     */
    private void notifyCustomer(Booking booking, String title, String message) {
        User customer = booking.getJob().getCustomer();
        if (customer == null || isSameUser(customer, providerUserOf(booking))) {
            return;
        }
        notifications.notify(customer, booking.getJob(), title, message);
    }

    /*
     * Provider notifications always go to the targeted provider's User
     * (provider.getUser()), never to provider.id and never to the customer.
     */
    private void notifyProvider(Booking booking, String title, String message) {
        User recipient = providerUserOf(booking);
        if (recipient == null || isSameUser(recipient, booking.getJob().getCustomer())) {
            return;
        }
        notifications.notify(recipient, booking.getJob(), title, message);
    }

    private static User providerUserOf(Booking booking) {
        return booking.getProvider() == null ? null : booking.getProvider().getUser();
    }

    private static boolean isSameUser(User first, User second) {
        if (first == null || second == null) {
            return false;
        }
        if (first == second) {
            return true;
        }
        Long firstId = first.getId();
        return firstId != null && firstId.equals(second.getId());
    }

    private static String formatRand(java.math.BigDecimal amount) {
        java.text.DecimalFormatSymbols symbols = java.text.DecimalFormatSymbols.getInstance(
                java.util.Locale.forLanguageTag("en-ZA"));
        symbols.setGroupingSeparator(' ');
        symbols.setDecimalSeparator(',');
        return "R" + new java.text.DecimalFormat("#,##0.00", symbols).format(amount);
    }

    /* MECHANIC -> "Mechanic", for readable API error messages. */
    private static String tradeName(Trade trade) {
        String name = trade.name().toLowerCase(java.util.Locale.ROOT);
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    /*
     * High-risk trades (electrician, plumber, locksmith, mechanic) may only
     * accept an open job or send a quote when that specific trade is VERIFIED
     * and its licence is not expired. Unverified providers can still sign in,
     * edit their profile, upload documents and browse open jobs.
     */
    private void requireTradeReady(ProviderProfile me, Trade trade) {
        if (!me.needsTradeVerification(trade)) return;
        String name = tradeName(trade);
        if (me.hasExpiredTradeVerification(trade)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Your " + name + " verification has expired. Renew it in Profile \u2192 Verification"
                            + " before accepting jobs or sending quotes.");
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Complete " + name + " verification before accepting this job or sending a quote."
                        + " Go to Profile \u2192 Verification to upload your documents.");
    }

    /* The customer sees this PIN on their job card and shares it once the work is done. */
    private void ensureCompletionPin(Booking booking) {
        if (booking.getCompletionPin() == null || booking.getCompletionPin().isBlank()) {
            booking.setCompletionPin(String.format("%06d", RANDOM.nextInt(1_000_000)));
        }
    }

    private Booking ownedByProvider(User providerUser, Long bookingId) {
        ProviderProfile me = profiles.findByUser(providerUser)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Create a provider profile first"));
        return bookings.findById(bookingId)
                .filter(b -> b.getProvider().getId().equals(me.getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));
    }

    private Booking ownedByCustomer(User customer, Long bookingId) {
        return bookings.findById(bookingId)
                .filter(b -> b.getJob().getCustomer().getId().equals(customer.getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));
    }

    private Booking ownedByUser(User user, Long bookingId) {
        Booking booking = bookings.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));
        if (!booking.getJob().getCustomer().getId().equals(user.getId())
                && !booking.getProvider().getUser().getId().equals(user.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not your booking");
        }
        return booking;
    }
}