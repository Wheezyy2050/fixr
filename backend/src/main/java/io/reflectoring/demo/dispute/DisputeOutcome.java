package io.reflectoring.demo.dispute;

/**
 * The outcome recorded when an admin resolves a dispute.
 */
public enum DisputeOutcome {
    RESOLVED_FOR_CUSTOMER,
    RESOLVED_FOR_PROVIDER,
    PARTIAL_RESOLUTION,
    NO_ACTION
}
