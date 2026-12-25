package io.reflectoring.demo.email;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Dev/test-safe email sender: logs the event key and a masked recipient, never
 * the body or any PII. Active when {@code fixr.email.enabled=false} (the
 * default), so automated tests and local runs never need SMTP credentials.
 */
@Component
@ConditionalOnProperty(name = "fixr.email.enabled", havingValue = "false", matchIfMissing = true)
public class LoggingEmailSender implements EmailSender {

    private static final Logger LOG = LoggerFactory.getLogger(LoggingEmailSender.class);

    @Override
    public void send(EmailMessage message) {
        String masked = mask(message.recipient());
        LOG.info("email event={} recipient={} outcome=queued (logging sender, email disabled)",
                message.templateKey(), masked);
    }

    private static String mask(String recipient) {
        if (recipient == null || recipient.isBlank()) {
            return "[no recipient]";
        }
        int at = recipient.indexOf('@');
        if (at <= 0) {
            return recipient.substring(0, 1) + "***@***";
        }
        return recipient.substring(0, 1) + "***@" + recipient.substring(at + 1).replaceAll(".", "*");
    }
}
