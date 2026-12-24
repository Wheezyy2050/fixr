package io.reflectoring.demo.verification;

/** Per-trade credential state stored on provider_trades.verification_status. */
public enum TradeVerificationStatus {
    UNVERIFIED,
    PENDING,
    VERIFIED,
    CHANGES_REQUESTED,
    REJECTED
}
