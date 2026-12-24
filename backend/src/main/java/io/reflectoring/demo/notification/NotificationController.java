package io.reflectoring.demo.notification;

import io.reflectoring.demo.user.User;
import io.reflectoring.demo.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationRepository notifications;
    private final NotificationService service;
    private final UserRepository users;

    public NotificationController(NotificationRepository notifications, NotificationService service,
                                  UserRepository users) {
        this.notifications = notifications;
        this.service = service;
        this.users = users;
    }

    @GetMapping
    public List<NotificationResponse> mine(@AuthenticationPrincipal Jwt jwt) {
        User user = currentUser(jwt);
        return notifications.findByUserOrderByCreatedAtDesc(user).stream()
                .map(NotificationResponse::from)
                .toList();
    }

    public record UnreadCount(long unread) {}

    public record ReadAll(int updated) {}

    /* Unread count is scoped to the authenticated user only. */
    @GetMapping("/unread-count")
    public UnreadCount unreadCount(@AuthenticationPrincipal Jwt jwt) {
        return new UnreadCount(notifications.countByUserAndReadFalse(currentUser(jwt)));
    }

    /* Mark-all-read touches only the authenticated user's own unread rows. */
    @PostMapping("/read-all")
    public ReadAll readAll(@AuthenticationPrincipal Jwt jwt) {
        User user = currentUser(jwt);
        List<Notification> mine = notifications.findByUserAndReadFalse(user);
        for (Notification notification : mine) {
            notification.setRead(true);
            notifications.save(notification);
        }
        return new ReadAll(mine.size());
    }

    @PostMapping("/{id}/read")
    public NotificationResponse read(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        User user = currentUser(jwt);
        Notification notification = notifications.findById(id)
                .filter(n -> n.getUser().getId().equals(user.getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found"));
        notification.setRead(true);
        return NotificationResponse.from(notifications.save(notification));
    }

    public record Deleted(long deleted) {}

    /* Clear touches only the authenticated user's own rows (service owns the transaction). */
    @DeleteMapping
    public Deleted deleteAll(@AuthenticationPrincipal Jwt jwt) {
        return new Deleted(service.deleteAllFor(currentUser(jwt)));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        service.deleteFor(currentUser(jwt), id);
    }

    private User currentUser(Jwt jwt) {
        return users.findByEmail(jwt.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown user"));
    }
}
