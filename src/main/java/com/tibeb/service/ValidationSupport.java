package com.tibeb.service;

import com.tibeb.domain.ValidationException;

import java.util.Arrays;

/**
 * Shared parameter-validation and sensitive-buffer cleanup helpers for Phase 4 services.
 */
final class ValidationSupport {

    private ValidationSupport() {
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

    static String requireNonBlank(String value, String fieldLabel) {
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
