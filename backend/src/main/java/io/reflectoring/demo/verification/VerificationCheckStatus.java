package io.reflectoring.demo.verification;

/** Outcome of one automated (or skipped) document pre-check. */
public enum VerificationCheckStatus {
    QUEUED,
    ANALYZED,
    FAILED,
    SKIPPED
}
