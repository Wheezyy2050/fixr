package io.reflectoring.demo.auth;

import io.reflectoring.demo.user.AccountDeletionService;
import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@Validated
public class MeController {

    private final UserRepository users;
    private final AccountDeletionService deletion;

    public MeController(UserRepository users, AccountDeletionService deletion) {
        this.users = users;
        this.deletion = deletion;
    }

    public record Me(Long id, String email, String role, String fullName) {}

    /* The display name lives in `users.full_name`; this is the single source of
     * truth for the logged-in person's name across the app. */
    @GetMapping("/api/me")
    public Me me(@AuthenticationPrincipal Jwt jwt) {
        User user = users.findByEmail(jwt.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown user"));
        return new Me(user.getId(), user.getEmail(), roleOf(user, jwt), user.getFullName());
    }

    /* Updates only the display name. Role, email and verification flags are
     * intentionally not writable here. */
    @PatchMapping("/api/me")
    public Me updateDisplayName(@AuthenticationPrincipal Jwt jwt,
                                @Valid @RequestBody UpdateDisplayName request) {
        User user = users.findByEmail(jwt.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown user"));

        String name = request.fullName().trim();
        if (name.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Display name cannot be blank");
        }
        if (name.length() < 2 || name.length() > 60) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Display name must be between 2 and 60 characters");
        }
        if (hasControlChar(name)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Display name contains invalid characters");
        }

        user.setFullName(name);
        users.save(user);
        return new Me(user.getId(), user.getEmail(), roleOf(user, jwt), user.getFullName());
    }

    /**
     * POPIA erasure: irreversibly anonymizes the authenticated account and
     * deletes its files. Changing the email invalidates the current JWT on the
     * next request, so the client signs out and wipes secure storage.
     */
    @DeleteMapping("/api/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAccount(@AuthenticationPrincipal Jwt jwt) {
        User user = users.findByEmail(jwt.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown user"));
        deletion.delete(user);
    }

    /*
     * Report the role the JWT actually grants (ADMIN_EMAILS adds ADMIN at
     * login), falling back to the stored role for tokens without the claim.
     * This is what the frontend routes on, so the UI always matches what the
     * token is allowed to do.
     */
    private static String roleOf(User user, Jwt jwt) {
        String claim = jwt.getClaimAsString("role");
        return claim == null || claim.isBlank() ? user.getRole().name() : claim;
    }

    public record UpdateDisplayName(@NotBlank String fullName) {}

    private static boolean hasControlChar(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isISOControl(s.charAt(i))) {
                return true;
            }
        }
        return false;
    }
}
