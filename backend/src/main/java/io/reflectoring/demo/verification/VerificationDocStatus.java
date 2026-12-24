package io.reflectoring.demo.verification;

/** Lifecycle of a vault file. PURGED rows keep their audit metadata. */
public enum VerificationDocStatus {
    ACTIVE,
    PURGED
}
