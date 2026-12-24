package io.reflectoring.demo.provider;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/* Provider trade matching is pure logic, so it runs without a database. */
class ProviderProfileTradesTest {

    @Test
    void keepsThePrimaryFirstAndMatchesEveryAssignedTrade() {
        ProviderProfile profile = new ProviderProfile();
        profile.setTrades(List.of(Trade.ELECTRICIAN, Trade.PLUMBER), Trade.PLUMBER);

        assertEquals(Trade.PLUMBER, profile.getTrade(), "legacy column follows the primary");
        assertEquals(Trade.PLUMBER, profile.getPrimaryTrade());
        assertEquals(List.of(Trade.PLUMBER, Trade.ELECTRICIAN), profile.getTrades());
        assertTrue(profile.offers(Trade.ELECTRICIAN));
        assertTrue(profile.offers(Trade.PLUMBER));
        assertFalse(profile.offers(Trade.CLEANER), "unassigned trades stay blocked");
    }

    @Test
    void defaultsThePrimaryToTheFirstTrade() {
        ProviderProfile profile = new ProviderProfile();
        profile.setTrades(List.of(Trade.CLEANER, Trade.GARDENER), null);

        assertEquals(Trade.CLEANER, profile.getPrimaryTrade());
        assertEquals(Trade.CLEANER, profile.getTrade());
    }

    @Test
    void fallsBackToTheLegacyColumnBeforeTradesAreSet() {
        ProviderProfile profile = new ProviderProfile();
        profile.setTrade(Trade.LOCKSMITH);

        assertEquals(List.of(Trade.LOCKSMITH), profile.getTrades());
        assertTrue(profile.offers(Trade.LOCKSMITH));
        assertFalse(profile.offers(Trade.PLUMBER));
    }

    @Test
    void rejectsAnEmptyTradeList() {
        ProviderProfile profile = new ProviderProfile();
        assertThrows(IllegalArgumentException.class, () -> profile.setTrades(List.of(), null));
    }

    @Test
    void keepsAnExistingTradesVerificationWhenTheTradeSetChanges() {
        ProviderProfile profile = new ProviderProfile();
        profile.setTrades(List.of(Trade.PLUMBER), Trade.PLUMBER);
        profile.tradeRow(Trade.PLUMBER).orElseThrow()
                .setVerificationStatus(io.reflectoring.demo.verification.TradeVerificationStatus.VERIFIED);

        profile.setTrades(List.of(Trade.PLUMBER, Trade.CARPENTER), Trade.CARPENTER);

        assertEquals(io.reflectoring.demo.verification.TradeVerificationStatus.VERIFIED,
                profile.tradeRow(Trade.PLUMBER).orElseThrow().getVerificationStatus());
        assertEquals(io.reflectoring.demo.verification.TradeVerificationStatus.UNVERIFIED,
                profile.tradeRow(Trade.CARPENTER).orElseThrow().getVerificationStatus());
        assertTrue(profile.isTradeVerified(Trade.PLUMBER));
    }

    @Test
    void gatesOnlyHighRiskTradesUntilVerified() {
        ProviderProfile profile = new ProviderProfile();
        profile.setTrades(List.of(Trade.PLUMBER, Trade.CLEANER), Trade.PLUMBER);

        assertTrue(profile.needsTradeVerification(Trade.PLUMBER), "high-risk needs a credential");
        assertFalse(profile.needsTradeVerification(Trade.CLEANER), "craft trades work immediately");

        profile.tradeRow(Trade.PLUMBER).orElseThrow()
                .setVerificationStatus(io.reflectoring.demo.verification.TradeVerificationStatus.VERIFIED);
        assertFalse(profile.needsTradeVerification(Trade.PLUMBER));
    }

    @Test
    void anExpiredCredentialNeverCountsAsVerified() {
        ProviderProfile profile = new ProviderProfile();
        profile.setTrades(List.of(Trade.PLUMBER), Trade.PLUMBER);
        var row = profile.tradeRow(Trade.PLUMBER).orElseThrow();
        row.setVerificationStatus(io.reflectoring.demo.verification.TradeVerificationStatus.VERIFIED);
        row.setLicenseExpiresAt(LocalDate.now().minusDays(1));

        assertFalse(profile.isTradeVerified(Trade.PLUMBER));
        assertTrue(profile.hasExpiredTradeVerification(Trade.PLUMBER));
        assertTrue(profile.needsTradeVerification(Trade.PLUMBER));
    }
}
