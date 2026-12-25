package io.reflectoring.demo.email;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class EmailSafetyTest {

    private static final Set<String> FORBIDDEN_KEYS = Set.of(
            "pin", "completionPin", "jwt", "token", "password", "secret", "idNumber", "bankAccount");

    @Test
    void dispatcherSwallowsSenderFailures() {
        EmailSender failing = mock(EmailSender.class);
        doThrow(new RuntimeException("SMTP down")).when(failing).send(any());
        EmailDispatcher dispatcher = new EmailDispatcher(failing);

        assertDoesNotThrow(() -> dispatcher.newJobOpen("pro@example.com", "Fix leak", "Plumber", "Sandton"));
        assertDoesNotThrow(() -> dispatcher.bookingCancelled("cust@example.com", "Sam", "Fix leak", null));
        assertDoesNotThrow(() -> dispatcher.rescheduleRequested("cust@example.com", "Sam", "Fix leak", "Tomorrow 10:00", null));
        assertDoesNotThrow(() -> dispatcher.disputeOpened("pro@example.com", "Jane", "Fix leak"));
        assertDoesNotThrow(() -> dispatcher.verificationDecision("pro@example.com", "Sam", "plumber", "Approved"));
    }

    @Test
    void loggingSenderNeverThrowsOnValidOrBlankRecipient() {
        LoggingEmailSender sender = new LoggingEmailSender();
        EmailMessage valid = EmailMessage.builder()
                .recipient("user@example.com")
                .subject("Test")
                .templateKey("booking.cancelled")
                .variable("jobTitle", "Fix tap")
                .build();
        EmailMessage blank = EmailMessage.builder()
                .recipient("")
                .subject("Test")
                .templateKey("chat.message")
                .build();

        assertDoesNotThrow(() -> sender.send(valid));
        assertDoesNotThrow(() -> sender.send(blank));
    }

    @Test
    void lifecycleEmailsCarryOnlySanitizedVariables() {
        EmailSender sender = mock(EmailSender.class);
        EmailDispatcher dispatcher = new EmailDispatcher(sender);

        dispatcher.newJobOpen("pro@example.com", "Fix leak", "Plumber", "Sandton");
        dispatcher.priceProposed("cust@example.com", "Sam", "Fix leak", "R450");
        dispatcher.priceAgreed("pro@example.com", "Jane", "Fix leak", "R450");
        dispatcher.priceDeclined("pro@example.com", "Jane", "Fix leak", "R450");
        dispatcher.chatMessage("cust@example.com", "Sam", "Fix leak");
        dispatcher.bookingCancelled("cust@example.com", "Sam", "Fix leak", null);
        dispatcher.rescheduleRequested("cust@example.com", "Sam", "Fix leak", "Mon 09:00", "Supplier delay");
        dispatcher.rescheduleConfirmed("pro@example.com", "Jane", "Fix leak", "Mon 09:00");
        dispatcher.rescheduleDeclined("pro@example.com", "Jane", "Fix leak", "Not home");
        dispatcher.disputeOpened("pro@example.com", "Jane", "Fix leak");
        dispatcher.verificationDecision("pro@example.com", "Sam", "plumber", "Approved");

        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(sender, times(11)).send(captor.capture());

        List<EmailMessage> sent = captor.getAllValues();
        for (EmailMessage message : sent) {
            for (String key : message.variables().keySet()) {
                assertFalse(FORBIDDEN_KEYS.contains(key),
                        "Forbidden key leaked into email " + message.templateKey() + ": " + key);
            }
            assertTrue(message.variables().values().stream().noneMatch(v -> v.contains("Bearer ")),
                    "Bearer token leaked into email " + message.templateKey());
        }
    }

    @Test
    void dispatcherSkipsNullRecipientSafely() {
        EmailSender sender = mock(EmailSender.class);
        EmailDispatcher dispatcher = new EmailDispatcher(sender);

        assertDoesNotThrow(() -> dispatcher.chatMessage(null, "Sam", "Fix leak"));
        verify(sender, times(0)).send(any());
    }
}
