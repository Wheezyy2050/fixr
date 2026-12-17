package io.reflectoring.demo.provider;

import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

@RestController
@RequestMapping("/api/providers")
public class ProviderController {

    private final ProviderProfileRepository profiles;
    private final UserRepository users;

    public ProviderController(ProviderProfileRepository profiles, UserRepository users) {
        this.profiles = profiles;
        this.users = users;
    }

    @PutMapping("/me")
    public ProfileResponse saveMine(@AuthenticationPrincipal Jwt jwt,
                                    @Valid @RequestBody ProfileRequest request) {
        User user = currentUser(jwt);

        ProviderProfile profile = profiles.findByUser(user).orElseGet(() -> {
            ProviderProfile created = new ProviderProfile();
            created.setUser(user);
            return created;
        });

        profile.setTrade(request.trade());
        profile.setArea(request.area().trim());
        profile.setBio(request.bio() == null ? null : request.bio().trim());
        profile.setYearsExperience(request.yearsExperience());

        return toResponse(profiles.save(profile));
    }

    @GetMapping("/me")
    public ProfileResponse getMine(@AuthenticationPrincipal Jwt jwt) {
        User user = currentUser(jwt);
        return profiles.findByUser(user)
                .map(this::toResponse)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No profile yet"));
    }

    @GetMapping
        public PageResponse<ProfileResponse> search(
        @RequestParam(required = false) Trade trade,
        @RequestParam(required = false) String area,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "10") int size) {

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 50);
        String areaFilter = area == null ? "" : area.trim();

        Pageable pageable = PageRequest.of(safePage, safeSize,
            Sort.by(Sort.Order.desc("verified"), Sort.Order.desc("id")));

        Page<ProviderProfile> result = (trade == null)
            ? profiles.findByAreaContainingIgnoreCase(areaFilter, pageable)
            : profiles.findByTradeAndAreaContainingIgnoreCase(trade, areaFilter, pageable);

        return new PageResponse<>(
            result.getContent().stream().map(this::toResponse).toList(),
            result.getNumber(),
            result.getSize(),
            result.getTotalElements(),
            result.getTotalPages());
}

    @GetMapping("/{id}")
    public ProfileResponse getById(@PathVariable Long id) {
        return profiles.findById(id)
                .map(this::toResponse)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Provider not found"));
    }

    private User currentUser(Jwt jwt) {
        return users.findByEmail(jwt.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown user"));
    }

    private ProfileResponse toResponse(ProviderProfile p) {
        return new ProfileResponse(
                p.getId(),
                p.getUser().getId(),
                p.getUser().getFullName(),
                p.getTrade(),
                p.getArea(),
                p.getBio(),
                p.getYearsExperience(),
                p.isVerified());
    }
}