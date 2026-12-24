package io.reflectoring.demo.dispute;

import io.reflectoring.demo.user.Role;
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

import java.util.List;

@RestController
@RequestMapping("/api/admin/disputes")
@Validated
public class AdminDisputeController {

    private final DisputeService service;
    private final UserRepository users;
    @Value("${fixr.disputes.enabled:false}")
    private boolean disputesEnabled;

    public AdminDisputeController(DisputeService service, UserRepository users) {
        this.service = service;
        this.users = users;
    }

    /* Admin-only: queue of disputes, optionally filtered by status. */
    @GetMapping
    public List<DisputeSummary> list(@AuthenticationPrincipal Jwt jwt,
                                     @RequestParam(required = false) DisputeStatus status) {
        if (!disputesEnabled) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found");
        }
        User me = currentUser(jwt);
        requireAdmin(me, jwt);
        return service.listDisputes(status);
    }

    /* Admin-only: dispute detail with message thread and job photos. */
    @GetMapping("/{id}")
    public DisputeDetail detail(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        if (!disputesEnabled) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found");
        }
        User me = currentUser(jwt);
        requireAdmin(me, jwt);
        return service.getDisputeDetail(id, me, true);
    }

    /* Admin-only: mark a dispute as under review. */
    @PostMapping("/{id}/review")
    @ResponseStatus(HttpStatus.OK)
    public DisputeResponse review(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        if (!disputesEnabled) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found");
        }
        User me = currentUser(jwt);
        requireAdmin(me, jwt);
        return service.reviewDispute(id, me, true);
    }

    /* Admin-only: resolve a dispute with an outcome and a required resolution note. */
    @PostMapping("/{id}/resolve")
    public DisputeResponse resolve(@AuthenticationPrincipal Jwt jwt,
                                   @PathVariable Long id,
                                   @Valid @RequestBody ResolveRequest request) {
        if (!disputesEnabled) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found");
        }
        User me = currentUser(jwt);
        requireAdmin(me, jwt);
        return service.resolveDispute(id, me, true, request.outcome(), request.resolutionNote());
    }

    private User currentUser(Jwt jwt) {
        return users.findByEmail(jwt.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown user"));
    }

    private void requireAdmin(User me, Jwt jwt) {
        boolean isAdmin = me.getRole() == Role.ADMIN || "ADMIN".equals(jwt.getClaimAsString("role"));
        if (!isAdmin) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admins only");
        }
    }
}
