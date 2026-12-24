package io.reflectoring.demo.verification;

import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/verification")
@ConditionalOnProperty(name = "fixr.verification.enabled", havingValue = "true")
public class VerificationController {

    private final VerificationService service;
    private final UserRepository users;

    public VerificationController(VerificationService service, UserRepository users) {
        this.service = service;
        this.users = users;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public VerificationResponse submit(@AuthenticationPrincipal Jwt jwt,
                                       @RequestParam("files") List<MultipartFile> files) {
        return VerificationResponse.forProvider(service.submit(currentUser(jwt), files));
    }

    @GetMapping("/mine")
    public VerificationResponse mine(@AuthenticationPrincipal Jwt jwt) {
        return service.latestFor(currentUser(jwt))
                .map(VerificationResponse::forProvider)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No request yet"));
    }

    private User currentUser(Jwt jwt) {
        return users.findByEmail(jwt.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown user"));
    }
}
