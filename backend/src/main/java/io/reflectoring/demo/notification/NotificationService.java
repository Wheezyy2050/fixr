package io.reflectoring.demo.notification;

import io.reflectoring.demo.job.Job;
import io.reflectoring.demo.user.User;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class NotificationService {

    private final NotificationRepository notifications;

    public NotificationService(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    public Notification notify(User recipient, Job job, String title, String message) {
        Notification notification = new Notification();
        notification.setUser(recipient);
        notification.setJob(job);
        notification.setTradeCategory(job.getTrade());
        notification.setTitle(title);
        notification.setMessage(message);
        return notifications.save(notification);
    }

    /* Clear-all touches only the given user's rows, inside one transaction. */
    @Transactional
    public long deleteAllFor(User user) {
        return notifications.deleteByUser(user);
    }

    /* Missing or another user's notification looks identical: 404, nothing deleted. */
    @Transactional
    public void deleteFor(User user, Long id) {
        Notification notification = notifications.findById(id)
                .filter(n -> n.getUser().getId().equals(user.getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found"));
        notifications.delete(notification);
    }
}
