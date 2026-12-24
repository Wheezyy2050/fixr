package io.reflectoring.demo.verification;

import io.reflectoring.demo.provider.Trade;
import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import io.reflectoring.demo.verification.VerificationDtos.ProviderVerificationSummary;
import io.reflectoring.demo.verification.VerificationDtos.VerificationDocumentView;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.Locale;

/* Provider's own per-trade verification dashboard and document uploads. */
@RestController
@RequestMapping("/api/providers/me/verification")
@ConditionalOnProperty(name = "fixr.verification.enabled", havingValue = "true")
public class ProviderVerificationController {

    private final ProviderVerificationService service;
    private final UserRepository users;

    public ProviderVerificationController(ProviderVerificationService service,
                                          UserRepository users) {
        this.service = service;
        this.users = users;
    }

    @GetMapping
    public ProviderVerificationSummary summary(@AuthenticationPrincipal Jwt jwt) {
        return service.summary(currentUser(jwt));
    }

    @PostMapping(value = "/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public VerificationDocumentView upload(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam("file") MultipartFile file,
            @RequestParam("docType") String docType,
            @RequestParam(value = "trade", required = false) String trade,
            @RequestParam(value = "registrationNumber", required = false) String registrationNumber,
            @RequestParam(value = "expiresAt", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate expiresAt) {
        return service.upload(currentUser(jwt), file, parseDocType(docType), parseTrade(trade),
                registrationNumber, expiresAt);
    }

    private static VerificationDocType parseDocType(String value) {
        try {
            return VerificationDocType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Unknown document type: " + value);
        }
    }

    private static Trade parseTrade(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return Trade.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Unknown trade: " + value);
        }
    }

    private User currentUser(Jwt jwt) {
        return users.findByEmail(jwt.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown user"));
    }
}
