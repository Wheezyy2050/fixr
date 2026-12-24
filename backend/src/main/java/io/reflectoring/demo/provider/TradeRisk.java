package io.reflectoring.demo.provider;

import java.util.EnumSet;
import java.util.Set;

/**
 * Central trade risk tiers. High-risk trades may only accept an open job or
 * send a quote once that specific trade is VERIFIED (and not expired).
 * Craft trades can work immediately; their Verified mark still waits for an
 * admin decision.
 */
public final class TradeRisk {

    private static final Set<Trade> HIGH_RISK = EnumSet.of(
            Trade.ELECTRICIAN, Trade.PLUMBER, Trade.LOCKSMITH, Trade.MECHANIC);

    private static final Set<Trade> CRAFT = EnumSet.of(
            Trade.HANDYMAN, Trade.CARPENTER, Trade.PAINTER, Trade.CLEANER, Trade.GARDENER);

    private TradeRisk() {
    }

    public static boolean isHighRisk(Trade trade) {
        return trade != null && HIGH_RISK.contains(trade);
    }

    public static boolean isCraft(Trade trade) {
        return trade != null && CRAFT.contains(trade);
    }

    /** True when working the trade needs a VERIFIED credential first. */
    public static boolean requiresVerifiedCredential(Trade trade) {
        return isHighRisk(trade);
    }
}
