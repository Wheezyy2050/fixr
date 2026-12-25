package io.reflectoring.demo.job;

import io.reflectoring.demo.booking.BookingRepository;
import io.reflectoring.demo.booking.BookingStatus;
import io.reflectoring.demo.location.GeoUtils;
import io.reflectoring.demo.provider.ProviderProfile;
import io.reflectoring.demo.provider.ProviderProfileRepository;
import io.reflectoring.demo.notification.NotificationService;
import io.reflectoring.demo.provider.AvailabilityStatus;
import io.reflectoring.demo.provider.Trade;
import io.reflectoring.demo.storage.FileStorageService;
import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import io.reflectoring.demo.email.EmailDispatcher;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/jobs")
public class JobController {

    private static final int MAX_PHOTOS = 3;

    private final JobRepository jobs;
    private final UserRepository users;
    private final FileStorageService storage;
    private final BookingRepository bookings;
    private final ProviderProfileRepository profiles;
    private final NotificationService notifications;

    /* Batch E9: best-effort transactional email (field-injected so existing
     * unit-test constructors keep compiling). */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private EmailDispatcher emails;

    public JobController(JobRepository jobs, UserRepository users, FileStorageService storage,
                         BookingRepository bookings, ProviderProfileRepository profiles,
                         NotificationService notifications) {
        this.jobs = jobs;
        this.users = users;
        this.storage = storage;
        this.bookings = bookings;
        this.profiles = profiles;
        this.notifications = notifications;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public JobResponse create(@AuthenticationPrincipal Jwt jwt,
                              @Valid @RequestBody JobRequest request) {
        Job job = new Job();
        job.setCustomer(currentUser(jwt));
        job.setTrade(request.trade());
        job.setTitle(request.title().trim());
        job.setDescription(request.description().trim());
        job.setArea(request.area().trim());
        applyAddress(job, request);
        job.setStatus(JobStatus.OPEN);
        addStatusHistory(job, JobStatus.OPEN);
        Job saved = jobs.save(job);
        notifyProviders(saved);
        return toResponse(saved, true);
    }

    private void notifyProviders(Job job) {
        List<io.reflectoring.demo.provider.ProviderProfile> nearby = profiles
                .findByTradeAndAreaContainingIgnoreCase(job.getTrade(), job.getArea(),
                        PageRequest.of(0, 50))
                .getContent();
        for (io.reflectoring.demo.provider.ProviderProfile p : nearby) {
            /* Only providers who are available receive new-job alerts. */
            if (p.getAvailability() == AvailabilityStatus.OFF_DUTY) {
                continue;
            }
            /* Only providers who actually work in the job's trade. */
            if (!p.offers(job.getTrade())) {
                continue;
            }
            User recipient = p.getUser();
            /* Each matching provider's own user only — never the job's customer/creator. */
            if (recipient == null || recipient == job.getCustomer()) {
                continue;
            }
            Long recipientId = recipient.getId();
            if (recipientId != null && recipientId.equals(job.getCustomer().getId())) {
                continue;
            }
            notifications.notify(recipient, job,
                    "New " + tradeLabel(job.getTrade()) + " job in " + job.getArea() + ": " + job.getTitle(),
                    job.getTitle() + " in " + job.getArea());
            if (emails != null && recipient.getEmail() != null) {
                emails.newJobOpen(recipient.getEmail(), job.getTitle(),
                        tradeLabel(job.getTrade()), job.getArea());
            }
        }
    }

    /* Legacy filename upload. The new job_photos API lives in JobPhotoController. */
    @PostMapping(value = "/{id}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE, params = "files")
    public JobResponse addPhotos(@AuthenticationPrincipal Jwt jwt,
                                 @PathVariable Long id,
                                 @RequestParam("files") List<MultipartFile> files) {
        User me = currentUser(jwt);
        Job job = jobs.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found"));

        if (!job.getCustomer().getId().equals(me.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not your job");
        }
        if (job.getStatus() != JobStatus.OPEN) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Job is not open");
        }
        if (files.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No photos sent");
        }
        if (job.getPhotos().size() + files.size() > MAX_PHOTOS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A job can have at most 3 photos");
        }

        job.getPhotos().addAll(storage.storeAll(files));
        return toResponse(jobs.save(job), true);
    }

    @GetMapping("/mine")
    public List<JobResponse> mine(@AuthenticationPrincipal Jwt jwt) {
        return jobs.findByCustomerOrderByCreatedAtDesc(currentUser(jwt))
                .stream()
                .map(j -> toResponse(j, true))
                .toList();
    }

    /*
     * The open-jobs board. A provider only ever sees OPEN jobs in their own
     * registered trades — never other trades, even with no filter, an empty
     * filter, or a trade they do not belong to. Multi-trade providers see jobs
     * across all of their registered trades (and zero outside them).
     */
    @GetMapping("/open")
    public List<OpenJobResponse> open(@AuthenticationPrincipal Jwt jwt,
                                      @RequestParam(required = false) List<Trade> trade) {
        User me = currentUser(jwt);
        ProviderProfile profile = profiles.findByUser(me).orElse(null);

        Set<Long> activeJobIds = profile == null
                ? Set.of()
                : bookings.findByProviderOrderByCreatedAtDesc(profile).stream()
                        .filter(b -> b.getStatus() == BookingStatus.PENDING
                                || b.getStatus() == BookingStatus.QUOTED
                                || b.getStatus() == BookingStatus.ACCEPTED)
                        .map(b -> b.getJob().getId())
                        .collect(Collectors.toSet());

        /* Trades this provider is registered to work in (primary first). */
        Set<Trade> allowedTrades = profile == null
                ? Set.of()
                : Set.copyOf(profile.getTrades());

        /* Effective trades: the provider's own trades, narrowed by any
         * explicitly requested trades they actually belong to. A request for
         * a trade outside their set contributes nothing. */
        Set<Trade> effectiveTrades;
        if (trade == null || trade.isEmpty()) {
            effectiveTrades = allowedTrades;
        } else {
            effectiveTrades = trade.stream()
                    .filter(allowedTrades::contains)
                    .collect(Collectors.toSet());
        }

        List<Job> openJobs = effectiveTrades.isEmpty()
                ? List.of()
                : jobs.findByStatusAndTradeInOrderByCreatedAtDesc(JobStatus.OPEN, effectiveTrades);

        return openJobs.stream()
                .filter(j -> !j.getCustomer().getId().equals(me.getId()))
                .filter(j -> !activeJobIds.contains(j.getId()))
                .map(j -> toOpenResponse(j, profile))
                .toList();
    }

    /*
     * The owner gets the full job. A provider already tied to the job gets the
     * normal (address-hidden until accepted) view. Everyone else may see an
     * OPEN job through the safe open-jobs shape. Anything else is a 404.
     */
    @GetMapping("/{id}")
    public Object getById(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        User me = currentUser(jwt);
        Job job = jobs.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found"));

        if (job.getCustomer().getId().equals(me.getId())) {
            return toResponse(job, true);
        }

        ProviderProfile profile = profiles.findByUser(me).orElse(null);
        if (profile != null && bookings.existsByJobAndProvider(job, profile)) {
            boolean accepted = bookings.existsByJobAndProviderAndStatus(job, profile, BookingStatus.ACCEPTED);
            return toResponse(job, accepted);
        }
        if (job.getStatus() == JobStatus.OPEN) {
            return toOpenResponse(job, profile);
        }
        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found");
    }

    private void applyAddress(Job job, JobRequest request) {
        String street = request.streetAddress() == null ? "" : request.streetAddress().trim();
        job.setStreetAddress(street.isEmpty() ? null : street);

        if (request.latitude() != null || request.longitude() != null) {
            if (!GeoUtils.validPoint(request.latitude(), request.longitude())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Send both latitude and longitude");
            }
            job.setLocation(GeoUtils.coarse(request.latitude()), GeoUtils.coarse(request.longitude()));
        }
    }

    private User currentUser(Jwt jwt) {
        return users.findByEmail(jwt.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown user"));
    }

    private JobResponse toResponse(Job j, boolean revealAddress) {
        boolean hasAddress = j.getStreetAddress() != null && !j.getStreetAddress().isBlank();
        return new JobResponse(
                j.getId(),
                j.getCustomer().getId(),
                j.getTrade(),
                j.getTitle(),
                j.getDescription(),
                j.getArea(),
                j.getStatus(),
                j.getCreatedAt(),
                j.getPhotos().stream().map(name -> "/api/images/" + name).toList(),
                revealAddress && hasAddress ? j.getStreetAddress() : null,
                hasAddress && !revealAddress,
                j.getStatusHistory().stream()
                        .map(h -> new JobStatusHistoryResponse(h.getStatus(), h.getChangedAt()))
                        .toList());
    }

    private OpenJobResponse toOpenResponse(Job j, ProviderProfile profile) {
        Double distance = profile == null
                ? null
                : GeoUtils.distanceKm(profile.getLatitude(), profile.getLongitude(),
                        j.getLatitude(), j.getLongitude());
        return new OpenJobResponse(
                j.getId(),
                j.getTitle(),
                j.getTrade(),
                j.getDescription(),
                j.getArea(),
                distance,
                j.getCreatedAt());
    }

    private void addStatusHistory(Job job, JobStatus status) {
        JobStatusHistory history = new JobStatusHistory();
        history.setStatus(status);
        job.getStatusHistory().add(history);
    }

    /* "PLUMBER" -> "Plumber", for readable notification titles. */
    private static String tradeLabel(Trade trade) {
        String name = trade.name().toLowerCase(java.util.Locale.ROOT);
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }
}
