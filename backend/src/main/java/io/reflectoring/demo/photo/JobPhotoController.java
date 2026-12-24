package io.reflectoring.demo.photo;

import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.List;
import java.util.Locale;

@RestController
@RequestMapping("/api/jobs/{jobId}/photos")
public class JobPhotoController {

    private final JobPhotoService service;
    private final UserRepository users;

    public JobPhotoController(JobPhotoService service, UserRepository users) {
        this.service = service;
        this.users = users;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE, params = "kind")
    @ResponseStatus(HttpStatus.CREATED)
    public JobPhotoResponse upload(@AuthenticationPrincipal Jwt jwt,
                                   @PathVariable Long jobId,
                                   @RequestParam("kind") String kind,
                                   @RequestParam(value = "file", required = false) MultipartFile file) {
        return service.upload(currentUser(jwt), jobId, parseKind(kind), file);
    }

    @GetMapping
    public List<JobPhotoResponse> list(@AuthenticationPrincipal Jwt jwt, @PathVariable Long jobId) {
        return service.list(currentUser(jwt), jobId);
    }

    @GetMapping("/{photoId}/content")
    public ResponseEntity<byte[]> content(@AuthenticationPrincipal Jwt jwt,
                                          @PathVariable Long jobId,
                                          @PathVariable Long photoId) {
        JobPhotoService.PhotoContent photo = service.content(currentUser(jwt), jobId, photoId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(photo.contentType()))
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.VARY, HttpHeaders.AUTHORIZATION)
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(10)).cachePrivate())
                .body(photo.data());
    }

    @DeleteMapping("/{photoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt,
                       @PathVariable Long jobId,
                       @PathVariable Long photoId) {
        service.delete(currentUser(jwt), jobId, photoId);
    }

    private JobPhotoKind parseKind(String value) {
        try {
            return JobPhotoKind.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Use kind=ISSUE or kind=COMPLETION");
        }
    }

    private User currentUser(Jwt jwt) {
        return users.findByEmail(jwt.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown user"));
    }
}
