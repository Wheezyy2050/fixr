package io.reflectoring.demo.dispute;

import io.reflectoring.demo.booking.Booking;
import io.reflectoring.demo.booking.BookingRepository;
import io.reflectoring.demo.booking.BookingStatus;
import io.reflectoring.demo.booking.QuoteScope;
import io.reflectoring.demo.chat.Conversation;
import io.reflectoring.demo.chat.ConversationRepository;
import io.reflectoring.demo.chat.ChatService;
import io.reflectoring.demo.chat.ChatDtos.MessagePage;
import io.reflectoring.demo.chat.ChatDtos.MessageResponse;
import io.reflectoring.demo.email.EmailDispatcher;
import io.reflectoring.demo.job.Job;
import io.reflectoring.demo.job.JobRepository;
import io.reflectoring.demo.job.JobStatus;
import io.reflectoring.demo.photo.JobPhotoResponse;
import io.reflectoring.demo.photo.JobPhotoService;
import io.reflectoring.demo.provider.ProviderProfile;
import io.reflectoring.demo.user.Role;
import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Service
public class DisputeService {

    /*
     * A dispute can be opened once the job is actually booked or further along.
     * COMPLETED stays eligible so a customer can still dispute finished work.
     */
    private static final Set<JobStatus> DISPUTABLE_JOB_STATUSES = EnumSet.of(
            JobStatus.BOOKED,
            JobStatus.ON_THE_WAY,
            JobStatus.IN_PROGRESS,
            JobStatus.COMPLETED);

    private final DisputeRepository disputes;
    private final BookingRepository bookings;
    private final JobRepository jobs;
    private final ConversationRepository conversations;
    private final UserRepository users;
    private final ChatService chat;
    private final JobPhotoService photos;

    /* Batch E9: best-effort transactional email (field-injected). */
    @Autowired(required = false)
    private EmailDispatcher emails;

    public DisputeService(DisputeRepository disputes,
                          BookingRepository bookings,
                          JobRepository jobs,
                          ConversationRepository conversations,
                          UserRepository users,
                          ChatService chat,
                          JobPhotoService photos) {
        this.disputes = disputes;
        this.bookings = bookings;
        this.jobs = jobs;
        this.conversations = conversations;
        this.users = users;
        this.chat = chat;
        this.photos = photos;
    }

    /* A customer or the assigned provider opens a dispute on an active booking. */
    @Transactional
    public DisputeResponse openDispute(User me, Long bookingId, String reason) {
        String trimmed = reason == null ? "" : reason.trim();
        if (trimmed.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A dispute reason is required");
        }
        if (trimmed.length() < 10) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The reason must be at least 10 characters");
        }
        if (trimmed.length() > 1000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The reason must be no more than 1000 characters");
        }

        Booking booking = bookings.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));

        boolean isCustomer = booking.getJob().getCustomer().getId().equals(me.getId());
        boolean isProvider = booking.getProvider().getUser().getId().equals(me.getId());
        if (!isCustomer && !isProvider) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only the customer or the assigned provider can open this dispute");
        }

        Job job = booking.getJob();
        if (job.getStatus() == JobStatus.CANCELLED || job.getStatus() == JobStatus.DISPUTED
                || booking.getStatus() == BookingStatus.CANCELLED || booking.getStatus() == BookingStatus.DISPUTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This booking is already cancelled or disputed");
        }
        if (booking.getStatus() != BookingStatus.ACCEPTED
                || !DISPUTABLE_JOB_STATUSES.contains(job.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A dispute can only be opened on a booked, in-progress or completed job");
        }

        if (disputes.existsByBookingIdAndStatus(bookingId, DisputeStatus.OPEN)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This booking already has an open dispute");
        }

        Dispute dispute = new Dispute();
        dispute.setBooking(booking);
        dispute.setOpenedBy(me);
        dispute.setReason(trimmed);
        dispute.setStatus(DisputeStatus.OPEN);
        dispute.setUpdatedAt(Instant.now());

        booking.setStatus(BookingStatus.DISPUTED);
        booking.setDisputeReason(trimmed);
        booking.setDisputedAt(Instant.now());
        job.setStatus(JobStatus.DISPUTED);
        jobs.save(job);

        Dispute saved;
        try {
            /* Flush here so a constraint clash becomes a clean 409, not a 500 at commit. */
            bookings.saveAndFlush(booking);
            saved = disputes.saveAndFlush(dispute);
        } catch (DataIntegrityViolationException ex) {
            /* A concurrent open (or drifted data) must not collapse into a 500. */
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This booking already has an open dispute. Refresh and try again.");
        }
        emailDisputeOpened(booking, me);
        return toResponse(saved);
    }

    /* Visible to the booking's customer, its assigned provider, or an admin. */
    @Transactional(readOnly = true)
    public DisputeResponse getDispute(User me, Long bookingId, boolean isAdmin) {
        Booking booking = bookings.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));

        boolean isCustomer = booking.getJob().getCustomer().getId().equals(me.getId());
        boolean isProvider = booking.getProvider().getUser().getId().equals(me.getId());
        if (!isCustomer && !isProvider && !isAdmin) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot view this dispute");
        }

        Dispute dispute = disputes.findByBookingIdOrderByCreatedAtDesc(bookingId).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No dispute on this booking"));
        return toResponse(dispute);
    }

    /* Admin-only: list disputes, optionally filtered by status. */
    @Transactional(readOnly = true)
    public List<DisputeSummary> listDisputes(DisputeStatus status) {
        List<Dispute> rows = status == null
                ? disputes.findAll()
                : disputes.findByStatusOrderByCreatedAtDesc(status);
        return rows.stream()
                .sorted((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()))
                .map(this::toSummary).toList();
    }

    /* Admin-only: dispute detail with message thread and job photos. */
    @Transactional(readOnly = true)
    public DisputeDetail getDisputeDetail(Long disputeId, User admin, boolean isAdmin) {
        if (!isAdmin) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admins only");
        }
        Dispute dispute = disputes.findById(disputeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Dispute not found"));

        Booking booking = dispute.getBooking();
        Job job = booking.getJob();

        List<MessageThreadItem> messages = List.of();
        Conversation conversation = conversations.findByJobAndProvider(job, booking.getProvider()).orElse(null);
        if (conversation != null) {
            MessagePage page = chat.history(admin, conversation.getId(), null, 50);
            messages = page.items().stream()
                    .map(m -> new MessageThreadItem(
                            m.id(),
                            m.senderId(),
                            m.senderId().equals(admin.getId()),
                            m.body(),
                            m.attachmentUrls(),
                            m.createdAt()))
                    .toList();
        }

        List<JobPhotoRef> photoRefs = photos.list(admin, job.getId()).stream()
                .map(p -> new JobPhotoRef(
                        p.id(),
                        p.kind().name(),
                        p.contentType(),
                        p.sizeBytes(),
                        p.createdAt(),
                        p.url(),
                        true))
                .toList();

        return new DisputeDetail(
                dispute.getId(),
                booking.getId(),
                job.getId(),
                job.getTitle(),
                job.getTrade().name(),
                job.getStatus(),
                booking.getStatus(),
                job.getCustomer().getFullName(),
                booking.getProvider().getUser().getFullName(),
                dispute.getStatus().name(),
                dispute.getReason(),
                dispute.getOutcome() == null ? null : dispute.getOutcome().name(),
                dispute.getResolutionNote(),
                dispute.getOpenedBy().getFullName(),
                dispute.getResolvedBy() == null ? null : dispute.getResolvedBy().getFullName(),
                dispute.getCreatedAt(),
                dispute.getUpdatedAt(),
                dispute.getResolvedAt(),
                job.getArea(),
                job.getStreetAddress(),
                QuoteScope.parse(booking.getIncludedItems()),
                QuoteScope.parse(booking.getExcludedItems()),
                booking.getEstimatedDurationMinutes(),
                messages,
                photoRefs);
    }

    /* Admin-only: mark a dispute as under review. */
    @Transactional
    public DisputeResponse reviewDispute(Long disputeId, User admin, boolean isAdmin) {
        if (!isAdmin) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admins only");
        }
        Dispute dispute = disputes.findById(disputeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Dispute not found"));
        if (dispute.isResolved()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An already resolved dispute cannot be re-opened");
        }
        dispute.setStatus(DisputeStatus.UNDER_REVIEW);
        dispute.setUpdatedAt(Instant.now());
        return toResponse(disputes.save(dispute));
    }

    /* Admin-only: resolve a dispute with an outcome and a required resolution note. */
    @Transactional
    public DisputeResponse resolveDispute(Long disputeId, User admin, boolean isAdmin,
                                          DisputeOutcome outcome, String resolutionNote) {
        if (!isAdmin) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admins only");
        }
        if (outcome == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An outcome is required");
        }
        String note = resolutionNote == null ? "" : resolutionNote.trim();
        if (note.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A resolution note is required");
        }

        Dispute dispute = disputes.findById(disputeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Dispute not found"));
        if (dispute.isResolved()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This dispute is already resolved");
        }

        dispute.setStatus(DisputeStatus.RESOLVED);
        dispute.setOutcome(outcome);
        dispute.setResolutionNote(note);
        dispute.setResolvedBy(admin);
        dispute.setResolvedAt(Instant.now());
        dispute.setUpdatedAt(Instant.now());

        /* Transition the booking cleanly, preserving status history and receipt data. */
        Booking booking = dispute.getBooking();
        Job job = booking.getJob();
        switch (outcome) {
            case RESOLVED_FOR_PROVIDER, PARTIAL_RESOLUTION -> {
                job.setStatus(JobStatus.COMPLETED);
                booking.setStatus(BookingStatus.ACCEPTED);
            }
            case RESOLVED_FOR_CUSTOMER -> {
                job.setStatus(JobStatus.CANCELLED);
                booking.setStatus(BookingStatus.CANCELLED);
            }
            case NO_ACTION -> {
                job.setStatus(JobStatus.BOOKED);
                booking.setStatus(BookingStatus.ACCEPTED);
            }
        }
        jobs.save(job);

        Dispute saved = disputes.save(dispute);
        return toResponse(saved);
    }

    /*
     * Best-effort dispute-opened emails to both parties. Never throws: email
     * is fire-and-forget so opening a dispute can never fail the request.
     * No document contents, ID numbers or reason text travel in the email.
     */
    private void emailDisputeOpened(Booking booking, User openedBy) {
        if (emails == null) return;
        Job job = booking.getJob();
        String openedByName = openedBy == null ? null : openedBy.getFullName();
        String title = job == null ? "your booking" : job.getTitle();
        User customer = job == null ? null : job.getCustomer();
        User provider = booking.getProvider() == null ? null : booking.getProvider().getUser();
        try {
            if (customer != null && customer.getEmail() != null
                    && (openedBy == null || !customer.getId().equals(openedBy.getId()))) {
                emails.disputeOpened(customer.getEmail(), openedByName, title);
            }
            if (provider != null && provider.getEmail() != null
                    && (openedBy == null || !provider.getId().equals(openedBy.getId()))) {
                emails.disputeOpened(provider.getEmail(), openedByName, title);
            }
        } catch (RuntimeException e) {
            /* Email must never break the dispute transaction. */
        }
    }

    private DisputeSummary toSummary(Dispute d) {
        Booking b = d.getBooking();
        Job j = b.getJob();
        return new DisputeSummary(
                d.getId(),
                b.getId(),
                j.getId(),
                j.getTitle(),
                j.getTrade().name(),
                j.getCustomer().getFullName(),
                b.getProvider().getUser().getFullName(),
                d.getStatus().name(),
                d.getReason(),
                d.getCreatedAt(),
                d.getUpdatedAt()
        );
    }

    private DisputeResponse toResponse(Dispute d) {
        Booking b = d.getBooking();
        Job j = b.getJob();
        return new DisputeResponse(
                d.getId(),
                b.getId(),
                j.getTitle(),
                j.getTrade().name(),
                j.getStatus(),
                b.getStatus(),
                d.getOpenedBy().getFullName(),
                d.getOpenedBy().getEmail(),
                d.getReason(),
                d.getStatus().name(),
                d.getOutcome() == null ? null : d.getOutcome().name(),
                d.getResolutionNote(),
                d.getResolvedBy() == null ? null : d.getResolvedBy().getFullName(),
                d.getCreatedAt(),
                d.getUpdatedAt(),
                d.getResolvedAt()
        );
    }
}
