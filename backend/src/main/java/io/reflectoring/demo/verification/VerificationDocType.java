package io.reflectoring.demo.verification;

/** Kinds of documents accepted by the private credential vault. */
public enum VerificationDocType {
    GOV_ID,
    PLUMBER_REGISTRATION,
    ELECTRICAL_LICENCE,
    TRADE_CERTIFICATE,
    PROOF_OF_ADDRESS,
    WORK_SAMPLE;

    /** Account-wide documents are not tied to one trade. */
    public boolean isAccountWide() {
        return this == GOV_ID || this == PROOF_OF_ADDRESS;
    }
}
