package io.reflectoring.demo.util;

/*
 * WhatsApp number normalization for South African providers.
 *
 * Stored form: international digits only, no `+`, spaces or dashes
 * (e.g. `27821234567`). Null/blank input returns null so a provider can
 * clear their number.
 */
public final class WhatsAppUtils {

    private WhatsAppUtils() {
    }

    /**
     * Normalize a WhatsApp number to international digits only.
     *
     * <ul>
     *   <li>SA local format `0XXXXXXXXX` (10 digits) -> `27XXXXXXXXX`</li>
     *   <li>International `+27...` or `27...` -> strip non-digits</li>
     *   <li>Valid 8-15 digit international numbers -> strip non-digits</li>
     *   <li>Anything else (wrong length, non-digits after stripping) -> throws</li>
     * </ul>
     *
     * @param input the raw number the provider typed, or null/blank to clear
     * @return normalized digits only, or null when input is null/blank
     * @throws IllegalArgumentException when the number cannot be normalized
     */
    public static String normalizeWhatsAppNumber(String input) {
        if (input == null || input.isBlank()) {
            return null;
        }

        String digits = input.replaceAll("\\D", "");

        /* SA local format: 0XXXXXXXXX (10 digits starting with 0) -> 27XXXXXXXXX */
        if (digits.startsWith("0") && digits.length() == 10) {
            digits = "27" + digits.substring(1);
        }

        /* Must be 8-15 digits (E.164 max length without the +) */
        if (digits.length() < 8 || digits.length() > 15) {
            throw new IllegalArgumentException(
                    "WhatsApp number must be a valid South African mobile number (8 to 15 digits)");
        }

        return digits;
    }

    /** True when the provider has a WhatsApp number on file. */
    public static boolean hasWhatsapp(String whatsappNumber) {
        return whatsappNumber != null && !whatsappNumber.isBlank();
    }
}
