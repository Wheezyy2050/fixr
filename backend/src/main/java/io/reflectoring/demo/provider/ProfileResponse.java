package io.reflectoring.demo.provider;

import java.util.List;

public record ProfileResponse(
        Long id,
        Long userId,
        String fullName,
        Trade trade,
        List<Trade> trades,
        String area,
        String bio,
        Integer yearsExperience,
        boolean verified,
        int serviceRadiusKm,
        boolean shareDistance,
        boolean hasLocation,
        Double distanceKm,
        AvailabilityStatus availability,
        List<String> portfolioPhotoUrls,
        List<QuoteTemplate> quoteTemplates,
        List<TradeVerificationSummary> tradeVerifications,
        String whatsappNumber,
        boolean hasWhatsapp,
        boolean ratingVerified,
        int verificationMinReviews,
        double verificationMinRating,
        int reviewCount,
        double averageRating) {
}
