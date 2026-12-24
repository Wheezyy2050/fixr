package io.reflectoring.demo.dispute;

/**
 * The lifecycle of a dispute: opened, picked up by an admin, then resolved.
 */
public enum DisputeStatus {
    OPEN,
    UNDER_REVIEW,
    RESOLVED
}
