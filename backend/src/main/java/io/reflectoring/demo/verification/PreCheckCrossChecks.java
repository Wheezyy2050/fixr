package io.reflectoring.demo.verification;

import io.reflectoring.demo.provider.Trade;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Deterministic cross-checks over an AI pre-check result.
 *
 * <p>The model only extracts text. Whether a name, date or trade is
 * suspicious is decided here in Java, so a prompt injection inside a document
 * can never talk its way past these rules.</p>
 */
public final class PreCheckCrossChecks {

    private PreCheckCrossChecks() {
    }

    /** Structured flags for the admin UI, plus short plain-English messages. */
    public record Result(
            boolean nameMismatch,
            boolean expired,
            boolean tradeMismatch,
            boolean duplicateRegistration,
            List<String> messages) {

        public static final Result EMPTY = new Result(false, false, false, false, List.of());
    }

    public static Result evaluate(String extractedName,
                                  LocalDate expiryDate,
                                  Boolean matchesRequestedTrade,
                                  String docTypeDetected,
                                  VerificationDocType expectedDocType,
                                  Trade expectedTrade,
                                  String providerDisplayName,
                                  boolean duplicateRegistration,
                                  LocalDate today) {
        boolean nameMismatch = extractedName != null
                && providerDisplayName != null
                && !namesLikelyMatch(extractedName, providerDisplayName);
        boolean expired = expiryDate != null && expiryDate.isBefore(today);
        boolean tradeMismatch = Boolean.FALSE.equals(matchesRequestedTrade)
                || (docTypeDetected != null
                    && expectedDocType != null
                    && !docTypeDetected.equals(expectedDocType.name()));

        Set<String> messages = new LinkedHashSet<>();
        if (nameMismatch) {
            messages.add("The name on the document does not match the provider's display name.");
        }
        if (expired) {
            messages.add("The document's expiry date has already passed.");
        }
        if (tradeMismatch) {
            messages.add("The document type or trade does not match this verification request.");
        }
        if (duplicateRegistration) {
            messages.add("This registration number is already verified for this trade on another account.");
        }
        return new Result(nameMismatch, expired, tradeMismatch, duplicateRegistration,
                List.copyOf(messages));
    }

    /**
     * Word-order-insensitive token overlap. A single letter counts as an
     * initial, so "J. Doe" matches "Jane Doe".
     */
    static boolean namesLikelyMatch(String first, String second) {
        Set<String> a = tokens(first);
        Set<String> b = tokens(second);
        if (a.isEmpty() || b.isEmpty()) {
            return true; // Nothing judgeable; do not invent a mismatch.
        }
        Set<String> smaller = a.size() <= b.size() ? a : b;
        Set<String> larger = smaller == a ? b : a;
        long matched = smaller.stream().filter(token -> containsToken(larger, token)).count();
        return matched >= Math.max(1, Math.ceil(smaller.size() * 0.6));
    }

    private static boolean containsToken(Set<String> haystack, String needle) {
        if (haystack.contains(needle)) {
            return true;
        }
        if (needle.length() == 1) {
            return haystack.stream().anyMatch(token -> token.startsWith(needle));
        }
        return false;
    }

    private static Set<String> tokens(String value) {
        Set<String> tokens = new LinkedHashSet<>();
        if (value == null) {
            return tokens;
        }
        for (String token : value.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            if (!token.isBlank()) {
                tokens.add(token);
            }
        }
        return tokens;
    }

    /** Convenience for callers that only have the display messages. */
    public static List<String> messages(Result result) {
        return result == null ? new ArrayList<>() : new ArrayList<>(result.messages());
    }
}
