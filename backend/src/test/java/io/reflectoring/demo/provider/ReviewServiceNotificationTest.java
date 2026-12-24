package io.reflectoring.demo.provider;

import io.reflectoring.demo.booking.Booking;
import io.reflectoring.demo.job.Job;
import io.reflectoring.demo.notification.NotificationService;
import io.reflectoring.demo.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ReviewServiceNotificationTest {

    private final ReviewRepository reviews = mock(ReviewRepository.class);
    private final NotificationService notifications = mock(NotificationService.class);
    private final ProviderProfile provider = mock(ProviderProfile.class);
    private final User providerUser = mock(User.class);
    private final User customer = mock(User.class);
    private final Booking booking = new Booking();
    private final Job job = new Job();
    private final List<Review> stored = new ArrayList<>();

    @BeforeEach
    void setUp() {
        when(provider.getUser()).thenReturn(providerUser);
        when(customer.getFullName()).thenReturn("A Customer");
        job.setTitle("Geyser repair");
        booking.setJob(job);
        when(reviews.findByProviderOrderByCreatedAtDesc(provider)).thenAnswer(invocation -> List.copyOf(stored));
        when(reviews.save(any(Review.class))).thenAnswer(invocation -> {
            Review review = invocation.getArgument(0);
            stored.add(review);
            return review;
        });
    }

    @Test
    void submissionNotifiesProviderUserAndNotCustomer() {
        ReviewService service = new ReviewService(reviews, notifications, 5, 4.5);

        service.submit(provider, customer, booking, 5, "Great work");

        verify(notifications).notify(eq(providerUser), eq(job), eq("New 5★ review"),
                contains("Geyser repair"));
        verify(notifications, never()).notify(eq(customer), any(), anyString(), anyString());
    }

    @Test
    void thresholdCrossingNotifiesProviderThatVerifiedProWasEarned() {
        addReviews(4, 5);
        ReviewService service = new ReviewService(reviews, notifications, 5, 4.5);

        service.submit(provider, customer, booking, 5, null);

        verify(notifications).notify(eq(providerUser), eq(job), eq("Verified Pro earned"),
                contains("4.5★"));
    }

    @Test
    void droppingBelowThresholdNotifiesProviderThatBadgeIsNoLongerActive() {
        addReviews(5, 5);
        ReviewService service = new ReviewService(reviews, notifications, 5, 4.5);

        service.submit(provider, customer, booking, 1, null);

        verify(notifications).notify(eq(providerUser), eq(job), eq("Verified Pro status changed"),
                contains("no longer active"));
    }

    private void addReviews(int count, int rating) {
        for (int i = 0; i < count; i++) {
            Review review = new Review();
            review.setProvider(provider);
            review.setCustomer(customer);
            review.setRating(rating);
            stored.add(review);
        }
    }
}
