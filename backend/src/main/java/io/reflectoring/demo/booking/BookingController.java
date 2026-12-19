package io.reflectoring.demo.booking;

import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingService service;
    private final UserRepository users;

    public BookingController(BookingService service, UserRepository users) {
        this.service = service;
        this.users = users;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BookingResponse create(@AuthenticationPrincipal Jwt jwt,
                                  @Valid @RequestBody BookingRequest request) {
        return toResponse(service.create(currentUser(jwt), request));
    }

    @GetMapping("/mine")
    public List<BookingResponse> mine(@AuthenticationPrincipal Jwt jwt) {
        return service.forCustomer(currentUser(jwt)).stream().map(this::toResponse).toList();
    }

    @GetMapping("/incoming")
    public List<BookingResponse> incoming(@AuthenticationPrincipal Jwt jwt) {
        return service.forProvider(currentUser(jwt)).stream().map(this::toResponse).toList();
    }

    @PatchMapping("/{id}/accept")
    public BookingResponse accept(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return toResponse(service.respond(currentUser(jwt), id, true));
    }

    @PatchMapping("/{id}/decline")
    public BookingResponse decline(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return toResponse(service.respond(currentUser(jwt), id, false));
    }

    private User currentUser(Jwt jwt) {
        return users.findByEmail(jwt.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown user"));
    }

    private BookingResponse toResponse(Booking b) {
        return new BookingResponse(
                b.getId(),
                b.getJob().getId(),
                b.getJob().getTitle(),
                b.getJob().getDescription(),
                b.getJob().getArea(),
                b.getJob().getPhotos().stream().map(name -> "/api/images/" + name).toList(),
                b.getProvider().getId(),
                b.getProvider().getUser().getFullName(),
                b.getJob().getCustomer().getId(),
                b.getJob().getCustomer().getFullName(),
                b.getMessage(),
                b.getStatus(),
                b.getCreatedAt());
    }
}