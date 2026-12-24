package io.reflectoring.demo.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/* Pure logic: no database or Spring context needed. */
class WhatsAppUtilsTest {

    @Test
    void convertsSaLocalFormatToInternationalDigits() {
        assertEquals("27821234567", WhatsAppUtils.normalizeWhatsAppNumber("082 123 4567"));
        assertEquals("27821234567", WhatsAppUtils.normalizeWhatsAppNumber("0821234567"));
    }

    @Test
    void stripsPlusAndNonDigitsFromInternationalFormat() {
        assertEquals("27821234567", WhatsAppUtils.normalizeWhatsAppNumber("+27821234567"));
        assertEquals("27821234567", WhatsAppUtils.normalizeWhatsAppNumber("27821234567"));
        assertEquals("27821234567", WhatsAppUtils.normalizeWhatsAppNumber("+27 82 123 4567"));
    }

    @Test
    void blankInputReturnsNull() {
        assertNull(WhatsAppUtils.normalizeWhatsAppNumber(null));
        assertNull(WhatsAppUtils.normalizeWhatsAppNumber(""));
        assertNull(WhatsAppUtils.normalizeWhatsAppNumber("   "));
    }

    @Test
    void acceptsValidInternationalLengths() {
        assertEquals("27821234567", WhatsAppUtils.normalizeWhatsAppNumber("27821234567")); // 11 digits
        assertEquals("12345678", WhatsAppUtils.normalizeWhatsAppNumber("12345678")); // 8 digits (min)
        assertEquals("123456789012345", WhatsAppUtils.normalizeWhatsAppNumber("123456789012345")); // 15 digits (max)
    }

    @Test
    void rejectsTooShort() {
        assertThrows(IllegalArgumentException.class,
                () -> WhatsAppUtils.normalizeWhatsAppNumber("1234567"));
    }

    @Test
    void rejectsTooLong() {
        assertThrows(IllegalArgumentException.class,
                () -> WhatsAppUtils.normalizeWhatsAppNumber("1234567890123456"));
    }

    @Test
    void hasWhatsapp() {
        assertEquals(true, WhatsAppUtils.hasWhatsapp("27821234567"));
        assertEquals(false, WhatsAppUtils.hasWhatsapp(null));
        assertEquals(false, WhatsAppUtils.hasWhatsapp(""));
    }
}
