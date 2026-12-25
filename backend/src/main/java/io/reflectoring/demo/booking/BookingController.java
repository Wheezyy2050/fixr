package io.reflectoring.demo.booking;

import io.reflectoring.demo.job.Job;
import io.reflectoring.demo.location.GeoUtils;
import io.reflectoring.demo.provider.ProviderProfile;
import io.reflectoring.demo.provider.ReviewRepository;
import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingService service;
    private final UserRepository users;
    private final ReviewRepository reviews;
    @Value("${fixr.disputes.enabled:false}")
    private boolean disputesEnabled;

    public BookingController(BookingService service, UserRepository users, ReviewRepository reviews) {
        this.service = service;
        this.users = users;
        this.reviews = reviews;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BookingResponse create(@AuthenticationPrincipal Jwt jwt,
                                  @Valid @RequestBody BookingRequest request) {
        return toResponse(service.create(currentUser(jwt), request), true);
    }

    /* A provider takes an open job directly or sends a quote for it. */
    @PostMapping("/apply")
    @ResponseStatus(HttpStatus.CREATED)
    public BookingResponse applyToOpenJob(@AuthenticationPrincipal Jwt jwt,
                                          @Valid @RequestBody OpenJobApplyRequest request) {
        return toResponse(service.applyToOpenJob(currentUser(jwt), request), false);
    }

    @GetMapping("/mine")
    public List<BookingResponse> mine(@AuthenticationPrincipal Jwt jwt) {
        return service.forCustomer(currentUser(jwt)).stream().map(b -> toResponse(b, true)).toList();
    }

    @GetMapping("/incoming")
    public List<BookingResponse> incoming(@AuthenticationPrincipal Jwt jwt) {
        return service.forProvider(currentUser(jwt)).stream().map(b -> toResponse(b, false)).toList();
    }

    @PatchMapping("/{id}/accept")
    public BookingResponse accept(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return toResponse(service.respond(currentUser(jwt), id, true), false);
    }

    @PatchMapping("/{id}/decline")
    public BookingResponse decline(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return toResponse(service.respond(currentUser(jwt), id, false), false);
    }

    @PatchMapping("/{id}/price")
    public BookingResponse setPrice(@AuthenticationPrincipal Jwt jwt,
                                    @PathVariable Long id,
                                    @Valid @RequestBody SetPriceRequest request) {
        return toResponse(service.setPrice(currentUser(jwt), id, request), false);
    }

    /* Customer-only two-way decision on the provider-set price. */
    @PostMapping("/{id}/price/approve")
    public BookingResponse approvePrice(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return toResponse(service.approvePrice(currentUser(jwt), id), true);
    }

    @PostMapping("/{id}/price/decline")
    public BookingResponse declinePrice(@AuthenticationPrincipal Jwt jwt,
                                        @PathVariable Long id,
                                        @RequestBody(required = false) @Valid DeclinePriceRequest request) {
        return toResponse(service.declinePrice(currentUser(jwt), id, request == null ? null : request.reason()), true);
    }

    @PatchMapping("/{id}/quote")
    public BookingResponse quote(@AuthenticationPrincipal Jwt jwt,
                                 @PathVariable Long id,
                                 @Valid @RequestBody QuoteRequest request) {
        return toResponse(service.quote(currentUser(jwt), id, request), false);
    }

    @PatchMapping("/{id}/accept-quote")
    public BookingResponse acceptQuote(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return toResponse(service.acceptQuote(currentUser(jwt), id), true);
    }

    @PatchMapping("/{id}/decline-quote")
    public BookingResponse declineQuote(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return toResponse(service.declineQuote(currentUser(jwt), id), true);
    }

    @PatchMapping("/{id}/status")
    public BookingResponse updateStatus(@AuthenticationPrincipal Jwt jwt,
                                        @PathVariable Long id,
                                        @RequestParam io.reflectoring.demo.job.JobStatus status,
                                        @RequestParam(required = false) String eta) {
        return toResponse(service.updateStatus(currentUser(jwt), id, status, eta), false);
    }

    /* Customer-only cancel (Batch E9): SecurityConfig pins this route to
     * CUSTOMER and ownedByUser() answers 403 for anyone else. */
    @PatchMapping("/{id}/cancel")
    public BookingResponse cancel(@AuthenticationPrincipal Jwt jwt,
                                  @PathVariable Long id,
                                  @RequestParam(required = false) String reason) {
        return toResponse(service.cancel(currentUser(jwt), id, reason), true);
    }

    /* Batch E9 rescheduling: provider proposes a window before work completes. */
    @PostMapping("/{id}/reschedule")
    public BookingResponse requestReschedule(@AuthenticationPrincipal Jwt jwt,
                                             @PathVariable Long id,
                                             @Valid @RequestBody RescheduleRequest request) {
        return toResponse(
                service.requestReschedule(currentUser(jwt), id, request.requestedFor(), request.note()),
                false);
    }

    /* Customer-only two-way decision on a requested reschedule. */
    @PostMapping("/{id}/reschedule/approve")
    public BookingResponse approveReschedule(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return toResponse(service.approveReschedule(currentUser(jwt), id), true);
    }

    @PostMapping("/{id}/reschedule/decline")
    public BookingResponse declineReschedule(@AuthenticationPrincipal Jwt jwt,
                                             @PathVariable Long id,
                                             @RequestBody(required = false) DeclineRescheduleRequest request) {
        return toResponse(
                service.declineReschedule(currentUser(jwt), id, request == null ? null : request.reason()),
                true);
    }

    /* Provider-only: release/withdraw from their own active booking. */
    @PostMapping("/{id}/release")
    public BookingResponse release(@AuthenticationPrincipal Jwt jwt,
                                   @PathVariable Long id,
                                   @RequestParam(required = false) String reason) {
        return toResponse(service.release(currentUser(jwt), id, reason), false);
    }

    @PatchMapping("/{id}/reopen")
    public BookingResponse reopen(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return toResponse(service.reopen(currentUser(jwt), id), true);
    }

    @PatchMapping("/{id}/dispute")
    public BookingResponse dispute(@AuthenticationPrincipal Jwt jwt,
                                   @PathVariable Long id,
                                   @RequestParam(required = false) String reason) {
        if (!disputesEnabled) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found");
        }
        return toResponse(service.dispute(currentUser(jwt), id, reason), true);
    }

    @PostMapping(value = "/{id}/complete", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public BookingResponse complete(@AuthenticationPrincipal Jwt jwt,
                                    @PathVariable Long id,
                                    @RequestParam(required = false) String pin,
                                    @RequestParam(required = false) List<MultipartFile> files) {
        return toResponse(service.complete(currentUser(jwt), id, pin, files), false);
    }

    private User currentUser(Jwt jwt) {
        return users.findByEmail(jwt.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown user"));
    }

    /* Customers always see their own address. Providers see it once they accept. */
    private BookingResponse toResponse(Booking b, boolean customerView) {
        Job job = b.getJob();
        ProviderProfile provider = b.getProvider();

        boolean hasAddress = job.getStreetAddress() != null && !job.getStreetAddress().isBlank();
        boolean reveal = customerView || b.getStatus() == BookingStatus.ACCEPTED;

        Double distance = GeoUtils.distanceKm(
                provider.getLatitude(), provider.getLongitude(), job.getLatitude(), job.getLongitude());
        if (customerView && !provider.isShareDistance()) {
            distance = null;
        }
        var review = reviews.findByBooking_Id(b.getId());
        Instant jobUpdatedAt = job.getStatusHistory().stream()
                .map(io.reflectoring.demo.job.JobStatusHistory::getChangedAt)
                .max(java.util.Comparator.naturalOrder())
                .orElse(job.getCreatedAt());

        return new BookingResponse(
                b.getId(),
                job.getId(),
                job.getTitle(),
                job.getDescription(),
                job.getArea(),
                job.getStatus(),
                job.getPhotos().stream().map(name -> "/api/images/" + name).toList(),
                reveal && hasAddress ? job.getStreetAddress() : null,
                hasAddress && !reveal,
                distance,
                provider.getId(),
                provider.getUser().getFullName(),
                provider.getTrades(),
                job.getCustomer().getId(),
                job.getCustomer().getFullName(),
                b.getMessage(),
                b.getStatus(),
                b.getCreatedAt(),
                b.getCallOutFee(),
                b.getLabor(),
                b.getParts(),
                b.getEta(),
                b.getEtaUpdatedAt(),
                b.getCancellationReason(),
                b.getCancelledAt(),
                b.getDisputeReason(),
                b.getDisputedAt(),
                b.getCompletionPhotos().stream().map(name -> "/api/images/" + name).toList(),
                customerView ? b.getCompletionPin() : null,
                QuoteScope.parse(b.getIncludedItems()),
                QuoteScope.parse(b.getExcludedItems()),
                b.getEstimatedDurationMinutes(),
                provider.getWhatsappNumber(),
                provider.getWhatsappNumber() != null && !provider.getWhatsappNumber().isBlank(),
                b.getAgreedPrice(),
                b.getAgreedPriceNote(),
                jobUpdatedAt,
                review.isPresent(),
                review.map(io.reflectoring.demo.provider.Review::getRating).orElse(null),
                b.getAgreedPriceStatus(),
                b.getPriceDeclineReason(),
                b.getPriceRespondedAt(),
                /* Role word only (CUSTOMER/PROVIDER) — never identity data. */
                b.getCancelledBy(),
                b.getRescheduleRequestedFor(),
                b.getRescheduleNote(),
                b.getRescheduleRequestedAt(),
                b.getRescheduleStatus(),
                b.getRescheduleRespondedAt());
    }
}
