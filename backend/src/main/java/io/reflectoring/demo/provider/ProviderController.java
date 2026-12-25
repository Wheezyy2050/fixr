package io.reflectoring.demo.provider;

import io.reflectoring.demo.booking.Booking;
import io.reflectoring.demo.booking.BookingRepository;
import io.reflectoring.demo.location.GeoUtils;
import io.reflectoring.demo.user.Role;
import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import io.reflectoring.demo.util.WhatsAppUtils;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.multipart.MultipartFile;
import io.reflectoring.demo.storage.FileStorageService;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@RestController
@RequestMapping("/api/providers")
public class ProviderController {

    private static final int MAX_NEARBY_CANDIDATES = 500;

    private final ProviderProfileRepository profiles;
    private final UserRepository users;
    private final BookingRepository bookings;
    private final FileStorageService storage;
    private final ReviewRepository reviews;
    private final ReviewService reviewService;
    private final FavoriteProviderRepository favorites;
    private final int verificationMinReviews;
    private final double verificationMinRating;

    public ProviderController(ProviderProfileRepository profiles, UserRepository users,
                              BookingRepository bookings, FileStorageService storage, ReviewRepository reviews,
                              ReviewService reviewService, FavoriteProviderRepository favorites,
                              @Value("${fixr.verification.min-rated-jobs:5}") int verificationMinReviews,
                              @Value("${fixr.verification.min-average-rating:4.5}") double verificationMinRating) {
        this.profiles = profiles;
        this.users = users;
        this.bookings = bookings;
        this.storage = storage;
        this.reviews = reviews;
        this.reviewService = reviewService;
        this.favorites = favorites;
        this.verificationMinReviews = verificationMinReviews;
        this.verificationMinRating = verificationMinRating;
    }

    @PutMapping("/me")
    @Transactional
    public ProfileResponse saveMine(@AuthenticationPrincipal Jwt jwt,
                                    @Valid @RequestBody ProfileRequest request) {
        User user = currentProvider(jwt);

        ProviderProfile profile = profiles.findByUser(user).orElseGet(() -> {
            ProviderProfile created = new ProviderProfile();
            created.setUser(user);
            return created;
        });

        applyTrades(profile, request);
        profile.setArea(request.area().trim());
        profile.setBio(request.bio() == null ? null : request.bio().trim());
        profile.setYearsExperience(request.yearsExperience());

        /* WhatsApp number: normalize or clear. Invalid input -> 400. */
        String rawWhatsapp = request.whatsappNumber();
        if (rawWhatsapp != null && !rawWhatsapp.isBlank()) {
            try {
                profile.setWhatsappNumber(WhatsAppUtils.normalizeWhatsAppNumber(rawWhatsapp));
            } catch (IllegalArgumentException e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
            }
        } else {
            profile.setWhatsappNumber(null);
        }

        if (Boolean.TRUE.equals(request.clearLocation())) {
            profile.clearLocation();
        } else if (request.latitude() != null || request.longitude() != null) {
            if (!GeoUtils.validPoint(request.latitude(), request.longitude())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Send both latitude and longitude");
            }
            profile.setLocation(GeoUtils.coarse(request.latitude()), GeoUtils.coarse(request.longitude()));
        }
        if (request.serviceRadiusKm() != null) {
            profile.setServiceRadiusKm(request.serviceRadiusKm());
        }
        if (request.shareDistance() != null) {
            profile.setShareDistance(request.shareDistance());
        }
        if (request.availability() != null) {
            profile.setAvailability(request.availability());
        }

        return toResponse(profiles.save(profile), null, true);
    }

    @GetMapping("/me")
    public ProfileResponse getMine(@AuthenticationPrincipal Jwt jwt) {
        User user = currentProvider(jwt);
        return profiles.findByUser(user)
                .map(p -> toResponse(p, null, true))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No profile yet"));
    }

    @GetMapping
    public PageResponse<ProfileResponse> search(
            @RequestParam(required = false) Trade trade,
            @RequestParam(required = false) String area,
            @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lng,
            @RequestParam(required = false) Integer maxKm,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 50);
        String areaFilter = area == null ? "" : area.trim();
        boolean nearMe = lat != null || lng != null;
        if (nearMe && !GeoUtils.validPoint(lat, lng)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Send both lat and lng as valid coordinates");
        }

        Sort verifiedFirst = Sort.by(Sort.Order.desc("verified"), Sort.Order.desc("id"));

        if (!nearMe) {
            Pageable pageable = PageRequest.of(safePage, safeSize, verifiedFirst);
            Page<ProviderProfile> result = (trade == null)
                    ? profiles.findByAreaContainingIgnoreCase(areaFilter, pageable)
                    : profiles.findByTradeAndAreaContainingIgnoreCase(trade, areaFilter, pageable);
            return new PageResponse<>(
                    result.getContent().stream()
                            .filter(p -> p.getAvailability() == AvailabilityStatus.ONLINE)
                            .map(p -> toResponse(p, null, false)).toList(),
                    result.getNumber(),
                    result.getSize(),
                    result.getContent().stream()
                            .filter(p -> p.getAvailability() == AvailabilityStatus.ONLINE).count(),
                    result.getTotalPages());
        }

        /* Near me: filter by distance in memory. Fine for hundreds of providers. */
        Pageable all = PageRequest.of(0, MAX_NEARBY_CANDIDATES, verifiedFirst);
        List<ProviderProfile> candidates = (trade == null)
                ? profiles.findByAreaContainingIgnoreCase(areaFilter, all).getContent()
                : profiles.findByTradeAndAreaContainingIgnoreCase(trade, areaFilter, all).getContent();
        Integer radiusCap = maxKm == null ? null : Math.min(Math.max(maxKm, 1), 200);

        List<Hit> hits = candidates.stream()
                .filter(p -> p.getAvailability() == AvailabilityStatus.ONLINE)
                .map(p -> new Hit(p, GeoUtils.distanceKm(lat, lng, p.getLatitude(), p.getLongitude())))
                .filter(h -> h.distanceKm() == null
                        ? radiusCap == null
                        : h.distanceKm() <= h.profile().getServiceRadiusKm()
                                && (radiusCap == null || h.distanceKm() <= radiusCap))
                .sorted(Comparator
                        .comparing((Hit h) -> !h.profile().isVerified())
                        .thenComparing((Hit h) -> h.distanceKm() == null ? Double.MAX_VALUE : h.distanceKm())
                        .thenComparing((Hit h) -> h.profile().getId(), Comparator.<Long>reverseOrder()))
                .toList();

        int total = hits.size();
        int from = Math.min(safePage * safeSize, total);
        int to = Math.min(from + safeSize, total);
        int totalPages = (total + safeSize - 1) / safeSize;

        return new PageResponse<>(
                hits.subList(from, to).stream().map(h -> toResponse(h.profile(), h.distanceKm(), false)).toList(),
                safePage,
                safeSize,
                total,
                totalPages);
    }

    @GetMapping("/{id}")
    public ProfileResponse getById(@PathVariable Long id) {
        return profiles.findById(id)
                .map(p -> toResponse(p, null, false))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Provider not found"));
    }

    @PatchMapping("/me/availability")
    public ProfileResponse setAvailability(@AuthenticationPrincipal Jwt jwt,
                                           @RequestParam AvailabilityStatus status) {
        User user = currentUser(jwt);
        ProviderProfile profile = profiles.findByUser(user)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No profile yet"));
        profile.setAvailability(status);
        return toResponse(profiles.save(profile), null, true);
    }

    @PutMapping("/me/quote-templates")
    public ProfileResponse setQuoteTemplates(@AuthenticationPrincipal Jwt jwt,
                                             @Valid @RequestBody List<QuoteTemplate> templates) {
        User user = currentUser(jwt);
        ProviderProfile profile = profiles.findByUser(user)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No profile yet"));
        if (templates.size() > 20) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "At most 20 templates");
        }
        profile.getQuoteTemplates().clear();
        profile.getQuoteTemplates().addAll(templates);
        return toResponse(profiles.save(profile), null, true);
    }

    @PostMapping(value = "/me/portfolio", consumes = org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE)
    public ProfileResponse addPortfolio(@AuthenticationPrincipal Jwt jwt,
                                        @RequestParam("files") List<MultipartFile> files) {
        User user = currentUser(jwt);
        ProviderProfile profile = profiles.findByUser(user)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No profile yet"));
        if (files.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No photos sent");
        }
        if (profile.getPortfolioPhotos().size() + files.size() > 12) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "At most 12 portfolio photos");
        }
        profile.getPortfolioPhotos().addAll(storage.storeAll(files));
        return toResponse(profiles.save(profile), null, true);
    }

    @PutMapping("/{id}/favorite")
    public boolean toggleFavorite(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        User customer = currentUser(jwt);
        ProviderProfile provider = profiles.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Provider not found"));
        return favorites.findByCustomerAndProvider(customer, provider)
                .map(existing -> {
                    favorites.delete(existing);
                    return false;
                })
                .orElseGet(() -> {
                    FavoriteProvider favorite = new FavoriteProvider();
                    favorite.setCustomer(customer);
                    favorite.setProvider(provider);
                    favorites.save(favorite);
                    return true;
                });
    }

    @GetMapping("/favorites/mine")
    public List<ProfileResponse> favoritesMine(@AuthenticationPrincipal Jwt jwt) {
        User customer = currentUser(jwt);
        return favorites.findByCustomerOrderByIdDesc(customer).stream()
                .map(f -> toResponse(f.getProvider(), null, false))
                .toList();
    }

    @GetMapping("/{id}/reviews")
    public ReviewSummary reviews(@PathVariable Long id) {
        ProviderProfile provider = profiles.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Provider not found"));
        List<ReviewResponse> items = reviews.findByProviderOrderByCreatedAtDesc(provider).stream()
                .map(r -> new ReviewResponse(r.getId(), r.getRating(), r.getComment(), r.getCustomer().getFullName(),
                        r.getCreatedAt(), isVerifiedBooking(r)))
                .toList();
        double average = items.isEmpty() ? 0 : items.stream().mapToInt(ReviewResponse::rating).average().orElse(0);
        return new ReviewSummary(average, items.size(), items);
    }

    /*
     * A review only counts as a verified booking when it is tied to a COMPLETED
     * job. Legacy rows without a booking link are grandfathered but stay false.
     */
    static boolean isVerifiedBooking(Review review) {
        io.reflectoring.demo.booking.Booking booking = review.getBooking();
        return booking != null && booking.getJob() != null
                && booking.getJob().getStatus() == io.reflectoring.demo.job.JobStatus.COMPLETED;
    }

    @PostMapping("/{id}/reviews")
    public ReviewResponse addReview(@AuthenticationPrincipal Jwt jwt,
                                    @PathVariable Long id,
                                    @Valid @RequestBody ReviewRequest request) {
        if (request.rating() < 1 || request.rating() > 5) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Rating must be between 1 and 5");
        }
        User customer = currentUser(jwt);
        ProviderProfile provider = profiles.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Provider not found"));
        if (request.bookingId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Choose the completed job you want to review");
        }
        Booking booking = bookings.findById(request.bookingId()).orElse(null);
        if (booking == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found");
        }
        if (!booking.getProvider().getId().equals(provider.getId())
                || !booking.getJob().getCustomer().getId().equals(customer.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This is not your completed job");
        }
        if (booking.getJob().getStatus() != io.reflectoring.demo.job.JobStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You can review after the job is completed");
        }
        if (reviews.existsByBooking_Id(booking.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This job has already been reviewed");
        }
        Review saved = reviewService.submit(provider, customer, booking, request.rating(), request.comment());
        return new ReviewResponse(saved.getId(), saved.getRating(), saved.getComment(),
                saved.getCustomer().getFullName(), saved.getCreatedAt(), isVerifiedBooking(saved));
    }

    private User currentUser(Jwt jwt) {
        return users.findByEmail(jwt.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown user"));
    }

    /* Profile edits are for providers. SecurityConfig also guards /api/providers/me. */
    private User currentProvider(Jwt jwt) {
        User user = currentUser(jwt);
        if (user.getRole() != Role.PROVIDER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only providers can manage a provider profile");
        }
        return user;
    }

    /*
     * Keeps provider_trades and the legacy single trade column in sync. When
     * `trades` is absent the request is treated as an old single-trade client.
     */
    private void applyTrades(ProviderProfile profile, ProfileRequest request) {
        List<Trade> selected = request.trades() != null
                ? parseTrades(request.trades())
                : request.trade() == null ? null : List.of(request.trade());
        if (selected == null || selected.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Choose at least one trade");
        }

        Trade primary = selected.get(0);
        if (request.primaryTrade() != null && !request.primaryTrade().isBlank()) {
            primary = parseTrade(request.primaryTrade());
            if (!selected.contains(primary)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "The primary trade must be one of your trades");
            }
        }
        profile.setTrades(selected, primary);
    }

    /* Deduplicates while keeping the order, and normalizes to the enum names. */
    private List<Trade> parseTrades(List<String> values) {
        Set<Trade> unique = new LinkedHashSet<>();
        for (String value : values) {
            if (value == null || value.isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Trade names cannot be empty");
            }
            unique.add(parseTrade(value));
        }
        if (unique.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Choose at least one trade");
        }
        return List.copyOf(unique);
    }

    private Trade parseTrade(String value) {
        try {
            return Trade.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Unknown trade: " + value.trim());
        }
    }

    private ProfileResponse toResponse(ProviderProfile p, Double distanceKm, boolean showWhatsApp) {
        String whatsappNumber = null;
        boolean hasWhatsapp = false;
        if (showWhatsApp) {
            whatsappNumber = p.getWhatsappNumber();
            hasWhatsapp = WhatsAppUtils.hasWhatsapp(whatsappNumber);
        }
        RatingVerification rating = RatingVerification.from(
                reviews.findByProviderOrderByCreatedAtDesc(p), verificationMinReviews, verificationMinRating);
        return new ProfileResponse(
                p.getId(),
                p.getUser().getId(),
                p.getUser().getFullName(),
                p.getPrimaryTrade(),
                p.getTrades(),
                p.getArea(),
                p.getBio(),
                p.getYearsExperience(),
                p.isVerified(),
                p.getServiceRadiusKm(),
                p.isShareDistance(),
                p.hasLocation(),
                p.isShareDistance() ? distanceKm : null,
                p.getAvailability(),
                p.getPortfolioPhotos().stream().map(name -> "/api/images/" + name).toList(),
                p.getQuoteTemplates(),
                p.getProviderTradeRows().stream()
                        .sorted(Comparator.comparing(ProviderTrade::isPrimary).reversed()
                                .thenComparing(row -> row.getTrade().ordinal()))
                        .map(row -> new TradeVerificationSummary(
                                row.getTrade(), row.getVerificationStatus(), row.isExpired()))
                        .toList(),
                whatsappNumber,
                hasWhatsapp,
                rating.ratingVerified(),
                verificationMinReviews,
                verificationMinRating,
                rating.reviewCount(),
                rating.averageRating());
    }

    private record Hit(ProviderProfile profile, Double distanceKm) {
    }
}
