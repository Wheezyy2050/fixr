package io.reflectoring.demo.booking;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;

/*
 * Shared parsing and validation for the optional quote scope line items and the
 * rough duration. The API accepts lists, the booking row stores one
 * newline-separated text value per list, and responses turn it back into lists.
 */
public final class QuoteScope {

    public static final int MAX_ITEMS = 15;
    public static final int MAX_ITEM_LENGTH = 120;
    public static final int MAX_DURATION_MINUTES = 1440;

    private QuoteScope() {
    }

    /* Trims, drops blanks, validates and joins the items into one stored value. */
    public static String normalize(List<String> items, String label) {
        if (items == null) return null;
        List<String> cleaned = new ArrayList<>();
        for (String raw : items) {
            if (raw == null) continue;
            String item = raw.trim();
            if (item.isEmpty()) continue;
            if (item.length() > MAX_ITEM_LENGTH) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        label + " items must be " + MAX_ITEM_LENGTH + " characters or less");
            }
            cleaned.add(item);
        }
        if (cleaned.size() > MAX_ITEMS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    label + " can list at most " + MAX_ITEMS + " items");
        }
        return cleaned.isEmpty() ? null : String.join("\n", cleaned);
    }

    public static List<String> parse(String stored) {
        if (stored == null || stored.isBlank()) return List.of();
        return stored.lines().map(String::trim).filter(item -> !item.isEmpty()).toList();
    }

    public static Integer duration(Integer minutes) {
        if (minutes == null) return null;
        if (minutes <= 0 || minutes > MAX_DURATION_MINUTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Estimated duration must be between 1 and " + MAX_DURATION_MINUTES + " minutes");
        }
        return minutes;
    }
}
