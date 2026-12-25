package io.reflectoring.demo.email;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * A sanitized, safe-to-log transactional email message.
 *
 * <p>Variables must never contain raw PII, secrets, JWTs, Completion PINs,
 * ID numbers, bank details or document contents. Callers are responsible for
 * sanitizing before construction; this record is the trust boundary.</p>
 */
public record EmailMessage(
        String recipient,
        String subject,
        String templateKey,
        Map<String, String> variables) {

    public EmailMessage {
        recipient = Objects.requireNonNull(recipient, "recipient");
        subject = Objects.requireNonNull(subject, "subject");
        templateKey = Objects.requireNonNull(templateKey, "templateKey");
        Map<String, String> safe = new LinkedHashMap<>();
        if (variables != null) {
            variables.forEach((k, v) -> {
                if (k != null && v != null) safe.put(k, v);
            });
        }
        variables = Map.copyOf(safe);
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String recipient;
        private String subject;
        private String templateKey;
        private final Map<String, String> variables = new LinkedHashMap<>();

        public Builder recipient(String recipient) {
            this.recipient = recipient;
            return this;
        }

        public Builder subject(String subject) {
            this.subject = subject;
            return this;
        }

        public Builder templateKey(String templateKey) {
            this.templateKey = templateKey;
            return this;
        }

        public Builder variable(String key, String value) {
            this.variables.put(key, value);
            return this;
        }

        public EmailMessage build() {
            return new EmailMessage(recipient, subject, templateKey, variables);
        }
    }
}
