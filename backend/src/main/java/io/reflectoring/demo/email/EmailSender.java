package io.reflectoring.demo.email;

/**
 * Sends one transactional email.
 *
 * <p>Implementations must never throw: failures are logged and swallowed so
 * the calling booking/review/chat transaction can never be rolled back or
 * fail because email is down.</p>
 */
@FunctionalInterface
public interface EmailSender {

    /**
     * Send one email. Safe to call from any transactional service method.
     *
     * @param message sanitized message (recipient, subject, template key,
     *                sanitized variables); never {@code null}
     */
    void send(EmailMessage message);
}
