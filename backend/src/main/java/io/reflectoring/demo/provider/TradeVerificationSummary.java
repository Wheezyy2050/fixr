package io.reflectoring.demo.provider;

import io.reflectoring.demo.verification.TradeVerificationStatus;

/**
 * Public, per-trade verification state. A trade is only marked verified when
 * its provider_trades row is VERIFIED and the licence has not expired.
 */
public record TradeVerificationSummary(
        Trade trade,
        TradeVerificationStatus status,
        boolean expired) {
}
