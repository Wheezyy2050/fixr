package io.reflectoring.demo.verification;

import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/* Owner/provider or admin access to a vault file. Never public. */
@RestController
@RequestMapping("/api/verification/documents")
@ConditionalOnProperty(name = "fixr.verification.enabled", havingValue = "true")
public class VerificationDocumentController {

    private final ProviderVerificationService service;
    private final UserRepository users;

    public VerificationDocumentController(ProviderVerificationService service,
                                           UserRepository users) {
        this.service = service;
        this.users = users;
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        service.deleteOwnDocument(currentUser(jwt), id);
    }

    @GetMapping("/{id}/content")
    public ResponseEntity<byte[]> content(@AuthenticationPrincipal Jwt jwt,
                                          @PathVariable Long id) {
        ProviderVerificationService.DocumentContent content =
                service.content(currentUser(jwt), id);
        MediaType type = MediaType.parseMediaType(content.contentType());

        ResponseEntity.BodyBuilder response = ResponseEntity.ok()
                .contentType(type)
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.VARY, HttpHeaders.AUTHORIZATION)
                .cacheControl(CacheControl.noStore());

        /* PDFs download as an attachment so a hostile file is never rendered inline. */
        if (MediaType.APPLICATION_PDF.equalsTypeAndSubtype(type)) {
            response.header(HttpHeaders.CONTENT_DISPOSITION,
                    ContentDisposition.attachment().filename(content.filename()).build().toString());
        }
        return response.body(content.data());
    }

    private User currentUser(Jwt jwt) {
        return users.findByEmail(jwt.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown user"));
    }
}
