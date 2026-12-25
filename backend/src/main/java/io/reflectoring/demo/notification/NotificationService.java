package io.reflectoring.demo.notification;

import io.reflectoring.demo.job.Job;
import io.reflectoring.demo.user.User;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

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

    /*
     * Delete stale workflow/progress notifications tied to one job for one
     * user (e.g. new-job alert, accepted, quote/price updates, On the way,
     * In progress). Post-job rating and Verified Pro notifications are left
     * untouched, as are notifications belonging to other jobs.
     */
    @Transactional
    public void clearWorkflowNotificationsFor(User user, Job job) {
        List<Notification> mine = notifications.findByUserAndJob(user, job);
        for (Notification notification : mine) {
            if (isWorkflowNotification(notification)) {
                notifications.delete(notification);
            }
        }
    }

    /* Missing or another user's notification looks identical: 404, nothing deleted. */
    @Transactional
    public void deleteFor(User user, Long id) {
        Notification notification = notifications.findById(id)
                .filter(n -> n.getUser().getId().equals(user.getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found"));
        notifications.delete(notification);
    }

    /*
     * True for workflow/progress notifications that go stale once a job is
     * completed. Post-job rating and Verified Pro notifications are kept.
     */
    private static boolean isWorkflowNotification(Notification notification) {
        String title = notification.getTitle() == null ? ""
                : notification.getTitle().toLowerCase(java.util.Locale.ROOT);
        return !(title.contains("review") || title.contains("verified pro"));
    }
}
