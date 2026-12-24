package io.reflectoring.demo.dispute;

import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/bookings")
@Validated
public class DisputeController {

    private final DisputeService service;
    private final UserRepository users;
    @Value("${fixr.disputes.enabled:false}")
    private boolean disputesEnabled;

    public DisputeController(DisputeService service, UserRepository users) {
        this.service = service;
        this.users = users;
    }

    /* Open a dispute: customer or the assigned provider on the booking. */
    @PostMapping("/{id}/disputes")
    @ResponseStatus(HttpStatus.CREATED)
    public DisputeResponse open(@AuthenticationPrincipal Jwt jwt,
                                @PathVariable Long id,
                                @Valid @RequestBody OpenDisputeRequest request) {
        if (!disputesEnabled) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found");
        }
        User me = currentUser(jwt);
        return service.openDispute(me, id, request.reason());
    }

    /* View the dispute on a booking: customer, assigned provider, or admin. */
    @GetMapping("/{id}/dispute")
    public DisputeResponse get(@AuthenticationPrincipal Jwt jwt,
                               @PathVariable Long id) {
        if (!disputesEnabled) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found");
        }
        JwtToken token = new JwtToken(jwt);
        User me = currentUser(jwt);
        return service.getDispute(me, id, token.isAdmin());
    }

    private User currentUser(Jwt jwt) {
        return users.findByEmail(jwt.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown user"));
    }

    /* Effective role as issued in the JWT (ADMIN can also come from ADMIN_EMAILS). */
    private static class JwtToken {
        private final boolean admin;
        JwtToken(Jwt jwt) {
            this.admin = "ADMIN".equals(jwt.getClaimAsString("role"));
        }
        boolean isAdmin() { return admin; }
    }
}
