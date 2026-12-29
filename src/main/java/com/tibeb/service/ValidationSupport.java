package com.tibeb.service;

import com.tibeb.domain.ValidationException;

import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Shared parameter-validation, email normalization, and sensitive-buffer cleanup helpers.
 */
public final class ValidationSupport {

    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Za-z0-9._%+'-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,63}$");

    private ValidationSupport() {
    }

    public static String normalizeAndValidateEmail(String email) {
        String trimmed = requireNonBlank(email, "Email address").toLowerCase(Locale.ROOT);
        if (trimmed.length() > 254 || !EMAIL_PATTERN.matcher(trimmed).matches()) {
            throw new ValidationException("Please enter a valid email address (for example, name@example.com).");
        }
        int at = trimmed.indexOf('@');
        String local = trimmed.substring(0, at);
        String domain = trimmed.substring(at + 1);
        if (local.startsWith(".") || local.endsWith(".") || local.contains("..")
                || domain.startsWith(".") || domain.endsWith(".") || domain.contains("..")
                || domain.startsWith("-") || domain.endsWith("-")) {
            throw new ValidationException("Please enter a valid email address (for example, name@example.com).");
        }
        return trimmed;
    }

    static long requirePositiveId(Long id, String fieldLabel) {
        if (id == null || id <= 0L) {
            throw new ValidationException(fieldLabel + " must be a positive identifier.");
        }
        return id;
    }

    static long requirePositiveId(long id, String fieldLabel) {
        if (id <= 0L) {
            throw new ValidationException(fieldLabel + " must be a positive identifier.");
        }
        return id;
    }

    public static String requireNonBlank(String value, String fieldLabel) {
        if (value == null || value.trim().isEmpty()) {
            throw new ValidationException(fieldLabel + " is required.");
        }
        return value.trim();
    }

    static String safeTrim(String value) {
        return value == null ? "" : value.trim();
    }

    static void clearChars(char[]... buffers) {
        if (buffers == null) {
            return;
        }
        for (char[] buffer : buffers) {
            if (buffer != null) {
                Arrays.fill(buffer, '\0');
            }
        }
    }
}
