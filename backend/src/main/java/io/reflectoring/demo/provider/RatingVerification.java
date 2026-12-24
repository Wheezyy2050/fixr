package io.reflectoring.demo.provider;

import java.util.List;

public record RatingVerification(int reviewCount, double averageRating, boolean ratingVerified) {

    public static RatingVerification from(List<Review> reviews, int minReviews, double minRating) {
        int count = reviews.size();
        double average = count == 0 ? 0 : reviews.stream()
                .mapToInt(Review::getRating)
                .average()
                .orElse(0);
        return new RatingVerification(count, average, isVerified(count, average, minReviews, minRating));
    }

    public static boolean isVerified(int reviewCount, double averageRating,
                                     int minReviews, double minRating) {
        return reviewCount >= minReviews && averageRating >= minRating;
    }
}
