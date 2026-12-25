package io.reflectoring.demo.email;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Best-effort transactional email dispatch for lifecycle events.
 *
 * <p>Dispatch is strictly fire-and-forget: a throwing sender, a broken SMTP
 * connection or a null recipient can never roll back the calling transaction
 * or fail the HTTP request. Every event method catches everything.</p>
 *
 * <p>Messages carry only sanitized variables: job title, trade label, area,
 * display names, outcome words. No raw ID numbers, bank details, document
 * contents, JWTs, passwords or Completion PINs ever reach an email.</p>
 */
@Service
public class EmailDispatcher {

    private static final Logger LOG = LoggerFactory.getLogger(EmailDispatcher.class);

    private final EmailSender sender;

    public EmailDispatcher(EmailSender sender) {
        this.sender = sender;
    }

    /* ------------------------------------------------------------------ */
    /* Lifecycle events                                                    */
    /* ------------------------------------------------------------------ */

    /** A new OPEN job matched online providers in the job's trade. */
    public void newJobOpen(String recipient, String jobTitle, String tradeLabel, String area) {
        if (recipient == null || recipient.isBlank()) return;
        send(EmailMessage.builder()
                .recipient(recipient)
                .subject("New " + tradeLabel + " job in " + area + ": " + jobTitle)
                .templateKey("job.new-open")
                .variable("jobTitle", jobTitle)
                .variable("trade", tradeLabel)
                .variable("area", area)
                .build());
    }

    /** Provider proposed (or updated) the agreed price for a booking. */
    public void priceProposed(String recipient, String providerName, String jobTitle, String amount) {
        send(EmailMessage.builder()
                .recipient(recipient)
                .subject("Quote for " + jobTitle)
                .templateKey("booking.price-proposed")
                .variable("providerName", providerName)
                .variable("jobTitle", jobTitle)
                .variable("amount", amount)
                .build());
    }

    /** Customer agreed the proposed price. */
    public void priceAgreed(String recipient, String customerName, String jobTitle, String amount) {
        send(EmailMessage.builder()
                .recipient(recipient)
                .subject("Price agreed for " + jobTitle)
                .templateKey("booking.price-agreed")
                .variable("customerName", customerName)
                .variable("jobTitle", jobTitle)
                .variable("amount", amount)
                .build());
    }

    /** Customer declined the proposed price. */
    public void priceDeclined(String recipient, String customerName, String jobTitle, String amount) {
        send(EmailMessage.builder()
                .recipient(recipient)
                .subject("Price declined for " + jobTitle)
                .templateKey("booking.price-declined")
                .variable("customerName", customerName)
                .variable("jobTitle", jobTitle)
                .variable("amount", amount)
                .build());
    }

    /** A new chat message arrived for the recipient (the other party). */
    public void chatMessage(String recipient, String senderName, String jobTitle) {
        if (recipient == null || recipient.isBlank()) return;
        send(EmailMessage.builder()
                .recipient(recipient)
                .subject("New message about " + jobTitle)
                .templateKey("chat.message")
                .variable("senderName", senderName)
                .variable("jobTitle", jobTitle)
                .build());
    }

    /** A booking/job was cancelled by one party; the other party is notified. */
    public void bookingCancelled(String recipient, String actorName, String jobTitle, String reason) {
        if (recipient == null || recipient.isBlank()) return;
        send(EmailMessage.builder()
                .recipient(recipient)
                .subject("Booking cancelled: " + jobTitle)
                .templateKey("booking.cancelled")
                .variable("actorName", actorName)
                .variable("jobTitle", jobTitle)
                .variable("reason", reason == null || reason.isBlank() ? "Not given" : reason)
                .build());
    }

    /** A reschedule was requested for a booking; the other party is notified. */
    public void rescheduleRequested(String recipient, String actorName, String jobTitle,
                                    String window, String note) {
        send(EmailMessage.builder()
                .recipient(recipient)
                .subject("Reschedule requested for " + jobTitle)
                .templateKey("booking.reschedule-requested")
                .variable("actorName", actorName)
                .variable("jobTitle", jobTitle)
                .variable("window", window)
                .variable("note", note == null || note.isBlank() ? "" : note)
                .build());
    }

    /** A reschedule was confirmed (approved) by the other party. */
    public void rescheduleConfirmed(String recipient, String actorName, String jobTitle, String window) {
        send(EmailMessage.builder()
                .recipient(recipient)
                .subject("Reschedule confirmed for " + jobTitle)
                .templateKey("booking.reschedule-confirmed")
                .variable("actorName", actorName)
                .variable("jobTitle", jobTitle)
                .variable("window", window)
                .build());
    }

    /** A reschedule was declined by the other party. */
    public void rescheduleDeclined(String recipient, String actorName, String jobTitle, String reason) {
        send(EmailMessage.builder()
                .recipient(recipient)
                .subject("Reschedule declined for " + jobTitle)
                .templateKey("booking.reschedule-declined")
                .variable("actorName", actorName)
                .variable("jobTitle", jobTitle)
                .variable("reason", reason == null || reason.isBlank() ? "Not given" : reason)
                .build());
    }

    /** A dispute was opened on a booking; both parties are notified. */
    public void disputeOpened(String recipient, String openedByName, String jobTitle) {
        send(EmailMessage.builder()
                .recipient(recipient)
                .subject("Dispute opened on " + jobTitle)
                .templateKey("dispute.opened")
                .variable("openedByName", openedByName)
                .variable("jobTitle", jobTitle)
                .build());
    }

    /** Verification decision (approved / rejected / changes requested) for a provider. */
    public void verificationDecision(String recipient, String providerName, String tradeLabel,
                                     String outcome) {
        send(EmailMessage.builder()
                .recipient(recipient)
                .subject("Verification " + outcome + " for " + tradeLabel)
                .templateKey("verification." + outcome.toLowerCase(java.util.Locale.ROOT).replace(' ', '-'))
                .variable("providerName", providerName)
                .variable("trade", tradeLabel)
                .variable("outcome", outcome)
                .build());
    }

    /* ------------------------------------------------------------------ */

    private void send(EmailMessage message) {
        if (message == null) {
            return;
        }
        try {
            sender.send(message);
        } catch (Throwable t) {
            /* Email must never break the caller: log and continue. */
            LOG.warn("email dispatch failed event={} recipient={} error={}",
                    message.templateKey(), maskForLog(message.recipient()), safe(t));
        }
    }

    private static String maskForLog(String recipient) {
        if (recipient == null || recipient.isBlank()) return "[no recipient]";
        int at = recipient.indexOf('@');
        if (at <= 0) return recipient.substring(0, 1) + "***";
        return recipient.substring(0, 1) + "***@" + recipient.substring(at + 1).replaceAll(".", "*");
    }

    private static String safe(Throwable t) {
        String text = t == null ? "unknown" : t.getClass().getSimpleName();
        String message = t == null || t.getMessage() == null ? "" : t.getMessage();
        if (message.length() > 120) message = message.substring(0, 120);
        return text + (message.isBlank() ? "" : ": " + message);
    }
}
