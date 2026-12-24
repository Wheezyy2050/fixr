package io.reflectoring.demo.provider;

import io.reflectoring.demo.booking.Booking;
import io.reflectoring.demo.job.Job;
import io.reflectoring.demo.notification.NotificationService;
import io.reflectoring.demo.user.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ReviewService {

    private final ReviewRepository reviews;
    private final NotificationService notifications;
    private final int minReviews;
    private final double minRating;

    public ReviewService(ReviewRepository reviews, NotificationService notifications,
                         @Value("${fixr.verification.min-rated-jobs:5}") int minReviews,
                         @Value("${fixr.verification.min-average-rating:4.5}") double minRating) {
        this.reviews = reviews;
        this.notifications = notifications;
        this.minReviews = minReviews;
        this.minRating = minRating;
    }

    @Transactional
    public Review submit(ProviderProfile provider, User customer, Booking booking,
                         int rating, String comment) {
        List<Review> previousReviews = reviews.findByProviderOrderByCreatedAtDesc(provider);
        boolean wasVerified = RatingVerification.from(previousReviews, minReviews, minRating).ratingVerified();

        Review review = new Review();
        review.setProvider(provider);
        review.setCustomer(customer);
        review.setBooking(booking);
        review.setRating(rating);
        review.setComment(comment == null || comment.isBlank() ? null : comment.trim());
        Review saved = reviews.save(review);

        Job job = booking.getJob();
        notifications.notify(provider.getUser(), job, "New " + rating + "★ review",
                customer.getFullName() + " rated your work on " + job.getTitle());

        List<Review> currentReviews = reviews.findByProviderOrderByCreatedAtDesc(provider);
        boolean isVerified = RatingVerification.from(currentReviews, minReviews, minRating).ratingVerified();
        if (wasVerified != isVerified) {
            notifications.notify(provider.getUser(), job,
                    isVerified ? "Verified Pro earned" : "Verified Pro status changed",
                    isVerified
                            ? "Your customer ratings earned Verified Pro status. Keep an average of "
                                    + minRating + "★ or higher to stay verified."
                            : "Your rating average is now below " + minRating
                                    + "★, so your Verified Pro badge is no longer active.");
        }
        return saved;
    }
}
