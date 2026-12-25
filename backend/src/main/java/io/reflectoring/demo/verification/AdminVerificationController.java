package io.reflectoring.demo.verification;

import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

@RestController
@RequestMapping("/api/admin/verification-requests")
@ConditionalOnProperty(name = "fixr.verification.enabled", havingValue = "true")
public class AdminVerificationController {

    private final VerificationService service;
    private final UserRepository users;

    public AdminVerificationController(VerificationService service,
                                       UserRepository users) {
        this.service = service;
        this.users = users;
    }

    @GetMapping
    public List<VerificationResponse> pending() {
        return service.pending().stream().map(VerificationResponse::forAdmin).toList();
    }

    @GetMapping("/{id}/documents/{filename}")
    public ResponseEntity<byte[]> document(@PathVariable Long id,
                                           @PathVariable String filename) throws IOException {
        Path file = service.documentPath(id, filename);
        if (!Files.exists(file)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found");
        }
        return ResponseEntity.ok()
                .contentType(mediaType(filename))
                .cacheControl(CacheControl.noStore())
                .body(Files.readAllBytes(file));
    }

    @PostMapping("/{id}/approve")
    public VerificationResponse approve(@PathVariable Long id,
                                        @AuthenticationPrincipal Jwt jwt) {
        User admin = currentUser(jwt);
        return VerificationResponse.forAdmin(service.approve(id, admin));
    }

    @PostMapping("/{id}/decline")
    public VerificationResponse decline(@PathVariable Long id,
                                        @AuthenticationPrincipal Jwt jwt,
                                        @Valid @RequestBody DeclineRequest request) {
        User admin = currentUser(jwt);
        return VerificationResponse.forAdmin(service.decline(id, request.note(), admin));
    }

    private User currentUser(Jwt jwt) {
        return users.findByEmail(jwt.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown user"));
    }

    private static MediaType mediaType(String filename) {
        if (filename.endsWith(".pdf")) return MediaType.APPLICATION_PDF;
        if (filename.endsWith(".png")) return MediaType.IMAGE_PNG;
        if (filename.endsWith(".webp")) return MediaType.parseMediaType("image/webp");
        return MediaType.IMAGE_JPEG;
    }
}
