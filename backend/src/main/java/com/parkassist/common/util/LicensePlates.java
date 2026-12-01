package com.parkassist.common.util;

import com.parkassist.common.exception.BusinessRuleException;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Registration-number handling shared by entry, exit and reporting.
 *
 * <p>Plates are stored as entered (trimmed, upper-cased, single-spaced) so they read naturally on tickets.
 * Comparisons use the {@link #matchKey(String) match key}: upper-case letters and digits only, so
 * "MH 12-AB 1234", "mh12ab1234" and "MH12AB1234" identify the same vehicle. Rows written before this rule
 * existed are matched the same way in SQL, so no data rewrite is needed.
 */
public final class LicensePlates {
    private static final Pattern ALLOWED = Pattern.compile("^[A-Z0-9][A-Z0-9 -]*[A-Z0-9]$");
    private static final Pattern HAS_LETTER = Pattern.compile("[A-Z]");
    private static final Pattern HAS_DIGIT = Pattern.compile("[0-9]");

    private LicensePlates() {
    }

    /** Validates and returns the display form of a registration number. */
    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BusinessRuleException("Vehicle registration number is required.");
        }
        String display = raw.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", " ");
        String key = matchKey(display);
        if (!ALLOWED.matcher(display).matches() || key.length() < 4 || key.length() > 12
                || !HAS_LETTER.matcher(key).find() || !HAS_DIGIT.matcher(key).find()) {
            throw new BusinessRuleException("Enter a valid registration number (4-12 letters and digits, e.g. MH12AB1234).");
        }
        if (display.length() > 20) {
            throw new BusinessRuleException("Registration number is too long.");
        }
        return display;
    }

    /** Separator-free, upper-case comparison key. Returns an empty string for null input. */
    public static String matchKey(String value) {
        if (value == null) return "";
        return value.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
    }
}
