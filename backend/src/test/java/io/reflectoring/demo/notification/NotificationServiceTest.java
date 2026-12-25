package io.reflectoring.demo.notification;

import io.reflectoring.demo.job.Job;
import io.reflectoring.demo.job.JobStatus;
import io.reflectoring.demo.provider.Trade;
import io.reflectoring.demo.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * clearWorkflowNotificationsFor deletes stale provider workflow/progress
 * notifications for one job, but keeps post-job rating and Verified Pro
 * notifications.
 */
class NotificationServiceTest {

    private final NotificationRepository notifications = mock(NotificationRepository.class);
    private final NotificationService service = new NotificationService(notifications);

    private final User provider = mock(User.class);
    private final Job job = new Job();

    @BeforeEach
    void setUp() {
        when(provider.getId()).thenReturn(1L);
        job.setTrade(Trade.PLUMBER);
        job.setStatus(JobStatus.BOOKED);
    }

    private Notification notification(Job job, String title) {
        Notification notification = new Notification();
        notification.setUser(provider);
        notification.setJob(job);
        notification.setTradeCategory(Trade.PLUMBER);
        notification.setTitle(title);
        notification.setMessage(title);
        return notification;
    }

    @Test
    void clearsWorkflowNotificationsForTheProvidersJob() {
        Notification newJobAlert = notification(job, "New Plumber job in Midrand: Leak");
        Notification workStarted = notification(job, "Work started");
        Notification onTheWay = notification(job, "Provider on the way");
        Notification priceUpdate = notification(job, "Price updated");

        when(notifications.findByUserAndJob(provider, job))
                .thenReturn(List.of(newJobAlert, workStarted, onTheWay, priceUpdate));

        service.clearWorkflowNotificationsFor(provider, job);

        verify(notifications).delete(newJobAlert);
        verify(notifications).delete(workStarted);
        verify(notifications).delete(onTheWay);
        verify(notifications).delete(priceUpdate);
    }

    @Test
    void keepsReviewAndVerifiedProNotifications() {
        Job completedJob = new Job();
        completedJob.setTrade(Trade.PLUMBER);
        completedJob.setStatus(JobStatus.COMPLETED);

        Notification review = notification(completedJob, "New 5★ review");
        Notification verifiedPro = notification(completedJob, "Verified Pro earned");
        Notification workflow = notification(completedJob, "Work started");

        when(notifications.findByUserAndJob(provider, completedJob))
                .thenReturn(List.of(review, verifiedPro, workflow));

        service.clearWorkflowNotificationsFor(provider, completedJob);

        verify(notifications).delete(workflow);
        verify(notifications, never()).delete(review);
        verify(notifications, never()).delete(verifiedPro);
    }
}
