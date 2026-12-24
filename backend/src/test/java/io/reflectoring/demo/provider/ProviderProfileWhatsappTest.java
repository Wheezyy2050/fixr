package io.reflectoring.demo.provider;

import io.reflectoring.demo.user.Role;
import io.reflectoring.demo.user.User;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/* ProviderProfile whatsappNumber storage and exposure rules. */
class ProviderProfileWhatsappTest {

    @Test
    void storesAndReturnsWhatsappNumber() {
        ProviderProfile profile = new ProviderProfile();
        profile.setWhatsappNumber("27821234567");

        assertEquals("27821234567", profile.getWhatsappNumber());
    }

    @Test
    void clearsWhatsappNumberToNull() {
        ProviderProfile profile = new ProviderProfile();
        profile.setWhatsappNumber("27821234567");
        profile.setWhatsappNumber(null);

        assertNull(profile.getWhatsappNumber());
    }

    @Test
    void profileResponseWithoutWhatsappWhenNotShowing() {
        /* Simulates public FindProviders / unengaged ProviderDetail: showWhatsApp=false. */
        User user = new User();
        user.setFullName("Jane Provider");
        user.setRole(Role.PROVIDER);

        ProviderProfile profile = new ProviderProfile();
        profile.setUser(user);
        profile.setTrade(Trade.PLUMBER);
        profile.setArea("Midrand");
        profile.setWhatsappNumber("27821234567");

        ProfileResponse response = toResponse(profile, null, false);

        assertNull(response.whatsappNumber());
        assertFalse(response.hasWhatsapp());
    }

    @Test
    void profileResponseWithWhatsappWhenShowing() {
        /* Simulates provider viewing their own profile, or an engaged booking: showWhatsApp=true. */
        User user = new User();
        user.setFullName("Jane Provider");
        user.setRole(Role.PROVIDER);

        ProviderProfile profile = new ProviderProfile();
        profile.setUser(user);
        profile.setTrade(Trade.PLUMBER);
        profile.setArea("Midrand");
        profile.setWhatsappNumber("27821234567");

        ProfileResponse response = toResponse(profile, null, true);

        assertEquals("27821234567", response.whatsappNumber());
        assertTrue(response.hasWhatsapp());
    }

    @Test
    void profileResponseWithoutWhatsappWhenNumberIsNullEvenIfShowing() {
        User user = new User();
        user.setFullName("Jane Provider");
        user.setRole(Role.PROVIDER);

        ProviderProfile profile = new ProviderProfile();
        profile.setUser(user);
        profile.setTrade(Trade.PLUMBER);
        profile.setArea("Midrand");

        ProfileResponse response = toResponse(profile, null, true);

        assertNull(response.whatsappNumber());
        assertFalse(response.hasWhatsapp());
    }

    /* Mirrors ProviderController.toResponse(profile, distanceKm, showWhatsApp). */
    private static ProfileResponse toResponse(ProviderProfile p, Double distanceKm, boolean showWhatsApp) {
        String whatsappNumber = null;
        boolean hasWhatsapp = false;
        if (showWhatsApp) {
            whatsappNumber = p.getWhatsappNumber();
            hasWhatsapp = whatsappNumber != null && !whatsappNumber.isBlank();
        }
        return new ProfileResponse(
                p.getId(),
                p.getUser().getId(),
                p.getUser().getFullName(),
                p.getPrimaryTrade(),
                p.getTrades(),
                p.getArea(),
                p.getBio(),
                p.getYearsExperience(),
                p.isVerified(),
                p.getServiceRadiusKm(),
                p.isShareDistance(),
                p.hasLocation(),
                p.isShareDistance() ? distanceKm : null,
                p.getAvailability(),
                p.getPortfolioPhotos().stream().map(name -> "/api/images/" + name).toList(),
                p.getQuoteTemplates(),
                p.getProviderTradeRows().stream()
                        .sorted(java.util.Comparator.comparing(io.reflectoring.demo.provider.ProviderTrade::isPrimary).reversed()
                                .thenComparing(row -> row.getTrade().ordinal()))
                        .map(row -> new TradeVerificationSummary(
                                row.getTrade(), row.getVerificationStatus(), row.isExpired()))
                        .toList(),
                whatsappNumber,
                hasWhatsapp,
                false,
                5,
                4.5,
                0,
                0);
    }
}
