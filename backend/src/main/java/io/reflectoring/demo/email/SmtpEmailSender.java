package io.reflectoring.demo.email;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * Real SMTP sender via Spring Mail. Active only when {@code fixr.email.enabled=true}.
 * Never throws: SMTP failures are logged and swallowed so the caller's
 * transaction is never affected.
 */
@Component
@ConditionalOnProperty(name = "fixr.email.enabled", havingValue = "true")
public class SmtpEmailSender implements EmailSender {

    private static final Logger LOG = LoggerFactory.getLogger(SmtpEmailSender.class);

    private final JavaMailSender mailSender;
    private final String from;

    public SmtpEmailSender(JavaMailSender mailSender,
                           @Value("${fixr.email.from:noreply@fixr.co.za}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    @Override
    public void send(EmailMessage message) {
        try {
            SimpleMailMessage mail = new SimpleMailMessage();
            mail.setFrom(from);
            mail.setTo(message.recipient());
            mail.setSubject(message.subject());
            StringBuilder body = new StringBuilder();
            body.append("Template: ").append(message.templateKey()).append("\n");
            message.variables().forEach((k, v) -> body.append(k).append(": ").append(v).append("\n"));
            mail.setText(body.toString());
            mailSender.send(mail);
            LOG.info("email event={} recipient={} outcome=sent (smtp)",
                    message.templateKey(), mask(message.recipient()));
        } catch (MailException ex) {
            LOG.warn("email event={} recipient={} outcome=failed (smtp): {}",
                    message.templateKey(), mask(message.recipient()), ex.getMessage());
        }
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
