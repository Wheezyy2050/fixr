package io.reflectoring.demo.verification;

/**
 * A pre-check that could not produce a usable result, with a message that is
 * safe to show an admin: never document bytes, ID numbers, base64 payloads or
 * API keys.
 */
public class PreCheckException extends RuntimeException {

    public PreCheckException(String safeMessage) {
        super(safeMessage);
    }
}
