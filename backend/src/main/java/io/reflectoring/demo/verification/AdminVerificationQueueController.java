package io.reflectoring.demo.verification;

import io.reflectoring.demo.provider.Trade;
import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import io.reflectoring.demo.verification.VerificationDtos.AdminVerificationDetail;
import io.reflectoring.demo.verification.VerificationDtos.AdminVerificationItem;
import io.reflectoring.demo.verification.VerificationDtos.ApproveTradeRequest;
import io.reflectoring.demo.verification.VerificationDtos.LatestCheckView;
import io.reflectoring.demo.verification.VerificationDtos.ReviewNoteRequest;
import io.reflectoring.demo.verification.VerificationDtos.VerificationDocumentView;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;

/* Admin verification queue and per-trade decisions. ADMIN only. */
@RestController
@RequestMapping("/api/admin/verifications")
@ConditionalOnProperty(name = "fixr.verification.enabled", havingValue = "true")
public class AdminVerificationQueueController {

    private final ProviderVerificationService service;
    private final UserRepository users;

    public AdminVerificationQueueController(ProviderVerificationService service,
                                            UserRepository users) {
        this.service = service;
        this.users = users;
    }

    @GetMapping
    public List<AdminVerificationItem> queue(@AuthenticationPrincipal Jwt jwt,
                                             @RequestParam(required = false) String status) {
        return service.adminQueue(currentUser(jwt), parseStatus(status));
    }

    @GetMapping("/{providerId}/{trade}")
    public AdminVerificationDetail detail(@AuthenticationPrincipal Jwt jwt,
                                          @PathVariable Long providerId,
                                          @PathVariable String trade) {
        return service.adminDetail(currentUser(jwt), providerId, parseTrade(trade));
    }

    @PostMapping("/{providerId}/{trade}/approve")
    public AdminVerificationDetail approve(@AuthenticationPrincipal Jwt jwt,
                                           @PathVariable Long providerId,
                                           @PathVariable String trade,
                                           @RequestBody(required = false) ApproveTradeRequest request) {
        return service.approve(currentUser(jwt), providerId, parseTrade(trade), request);
    }

    @PostMapping("/{providerId}/{trade}/request-changes")
    public AdminVerificationDetail requestChanges(@AuthenticationPrincipal Jwt jwt,
                                                  @PathVariable Long providerId,
                                                  @PathVariable String trade,
                                                  @RequestBody ReviewNoteRequest request) {
        return service.requestChanges(currentUser(jwt), providerId, parseTrade(trade), request.note());
    }

    @PostMapping("/{providerId}/{trade}/reject")
    public AdminVerificationDetail reject(@AuthenticationPrincipal Jwt jwt,
                                          @PathVariable Long providerId,
                                          @PathVariable String trade,
                                          @RequestBody ReviewNoteRequest request) {
        return service.reject(currentUser(jwt), providerId, parseTrade(trade), request.note());
    }

    @PostMapping("/documents/{id}/purge")
    public VerificationDocumentView purge(@AuthenticationPrincipal Jwt jwt,
                                          @PathVariable Long id) {
        return service.purgeDocument(currentUser(jwt), id);
    }

    /* Queues a fresh advisory pre-check; it never approves anything. */
    @PostMapping("/documents/{id}/precheck")
    public ResponseEntity<LatestCheckView> precheck(@AuthenticationPrincipal Jwt jwt,
                                                    @PathVariable Long id) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(service.queuePreCheck(currentUser(jwt), id));
    }

    private static TradeVerificationStatus parseStatus(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return TradeVerificationStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Unknown verification status: " + value);
        }
    }

    private static Trade parseTrade(String value) {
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
