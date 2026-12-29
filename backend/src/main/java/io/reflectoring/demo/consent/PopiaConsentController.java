package io.reflectoring.demo.consent;

import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import io.reflectoring.demo.audit.SecurityAuditService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

/**
 * POPIA consent endpoints for the logged-in user.
 *
 * <p>Grant and view consent for verification document uploads and credential
 * processing. Withdrawal halts further automated processing but keeps the
 * record for the audit trail.</p>
 */
@RestController
@RequestMapping("/api/popia/consent")
public class PopiaConsentController {

    private final PopiaConsentService service;
    private final UserRepository users;

    public PopiaConsentController(PopiaConsentService service, UserRepository users) {
        this.service = service;
        this.users = users;
    }

    /** Current consent status for every purpose (grant, withdraw, view). */
    @GetMapping
    public ConsentStatusResponse status(@AuthenticationPrincipal Jwt jwt) {
        User user = currentUser(jwt);
        List<PurposeConsent> purposes = List.of(
                new PurposeConsent(PopiaConsent.ConsentType.VERIFICATION_DOCUMENTS.name(),
                        service.consentStatus(user.getId(), PopiaConsent.ConsentType.VERIFICATION_DOCUMENTS)),
                new PurposeConsent(PopiaConsent.ConsentType.CREDENTIAL_PROCESSING.name(),
                        service.consentStatus(user.getId(), PopiaConsent.ConsentType.CREDENTIAL_PROCESSING)));
        return new ConsentStatusResponse(service.policyVersion(), purposes);
    }

    /** Grant (or re-grant) consent for a purpose. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SafeConsentView grant(@AuthenticationPrincipal Jwt jwt,
                                 @Valid @RequestBody GrantConsentRequest request) {
        User user = currentUser(jwt);
        PopiaConsent.ConsentType type = parseType(request.consentType());
        return new SafeConsentView(service.grantConsent(user.getId(), type, request.purpose()));
    }

    /** Withdraw active consent for a purpose, halting further automated processing. */
    @DeleteMapping("/{consentType}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void withdraw(@AuthenticationPrincipal Jwt jwt,
                         @PathVariable String consentType) {
        User user = currentUser(jwt);
        PopiaConsent.ConsentType type = parseType(consentType);
        service.withdrawConsent(user.getId(), type);
    }

    /** Full consent history for the logged-in user (audit-friendly view). */
    @GetMapping("/history")
    public List<SafeConsentView> history(@AuthenticationPrincipal Jwt jwt) {
        User user = currentUser(jwt);
        return service.consentsFor(user.getId()).stream()
                .map(SafeConsentView::new)
                .toList();
    }

    private User currentUser(Jwt jwt) {
        return users.findByEmail(jwt.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown user"));
    }

    private PopiaConsent.ConsentType parseType(String value) {
        try {
            return PopiaConsent.ConsentType.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Unknown consent type: " + value);
        }
    }

    /* ---------------------------------------------------------------- DTOs */

    public record ConsentStatusResponse(String policyVersion,
                                        List<PurposeConsent> purposes) {
    }

    public record PurposeConsent(String consentType,
                                 PopiaConsent.ConsentStatus status) {
    }

    public record GrantConsentRequest(@NotBlank String consentType,
                                      @NotBlank String purpose) {
    }

    /* Never serialize the PopiaConsent entity: its User back-reference carries
     * the email and password hash. Expose only the caller's own consent rows. */
    public record SafeConsentView(Long id, String consentType, String purpose,
                                  String policyVersion, String status, boolean active,
                                  Instant grantedAt, Instant withdrawnAt) {
        public SafeConsentView(PopiaConsent c) {
            this(c.getId(), c.getConsentType().name(), c.getPurpose(), c.getPolicyVersion(),
                    c.getStatus().name(), c.isActive(), c.getGrantedAt(), c.getWithdrawnAt());
        }
    }
}
