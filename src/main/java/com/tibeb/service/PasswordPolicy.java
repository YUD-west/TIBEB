package com.tibeb.service;

import com.tibeb.domain.ValidationException;

import java.util.Set;

/**
 * Validates administrator passwords strictly against the owner-approved TIBEB password policy:
 * minimum 12 characters, no max cap, no character-class combination formula, no uniform-character
 * or full-name reuse restriction, while rejecting blank/whitespace-only passwords, common weak
 * passwords, and case-insensitive username reuse.
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 12;

    private static final Set<String> WEAK_PASSWORDS = Set.of(
            "password1234",
            "password12345",
            "password123456",
            "123456789012",
            "1234567890123",
            "12345678901234",
            "qwerty123456",
            "qwertyuiop12",
            "qwertyuiopas",
            "administrator",
            "admin1234567",
            "adminpassword",
            "tibebadmin12",
            "tibebadmin123",
            "tibebdesktop",
            "welcome12345",
            "changeme1234",
            "letmein12345",
            "passphrase12",
            "iloveyou1234",
            "trustno12345",
            "abc123def456",
            "ethiopia1234"
    );

    private PasswordPolicy() {
    }

    public static void validate(char[] password, String username) {
        if (password == null || password.length == 0) {
            throw new ValidationException("Password is required and cannot be blank.");
        }
        int[] bounds = trimmedBounds(password);
        int trimmedLength = bounds[1] - bounds[0];
        if (trimmedLength == 0) {
            throw new ValidationException("Password is required and cannot be blank.");
        }
        if (trimmedLength < MIN_LENGTH) {
            throw new ValidationException("Password must be at least " + MIN_LENGTH + " characters long.");
        }

        String trimmedUsername = username == null ? "" : username.trim();
        if (!trimmedUsername.isEmpty() && equalsSliceIgnoreCase(password, bounds[0], bounds[1], trimmedUsername)) {
            throw new ValidationException("Password cannot reuse the administrator username.");
        }

        if (matchesWeakDenylist(password, bounds[0], bounds[1])) {
            throw new ValidationException("Password is too common or weak. Choose a stronger passphrase.");
        }
    }

    private static int[] trimmedBounds(char[] chars) {
        int start = 0;
        int end = chars.length;
        while (start < end && Character.isWhitespace(chars[start])) {
            start++;
        }
        while (end > start && Character.isWhitespace(chars[end - 1])) {
            end--;
        }
        return new int[]{start, end};
    }

    private static boolean equalsSliceIgnoreCase(char[] candidate, int start, int end, String target) {
        int len = end - start;
        if (len != target.length()) {
            return false;
        }
        for (int i = 0; i < len; i++) {
            char a = Character.toLowerCase(candidate[start + i]);
            char b = Character.toLowerCase(target.charAt(i));
            if (a != b) {
                return false;
            }
        }
        return true;
    }

    private static boolean matchesWeakDenylist(char[] candidate, int start, int end) {
        for (String weak : WEAK_PASSWORDS) {
            if (equalsSliceIgnoreCase(candidate, start, end, weak)) {
                return true;
            }
        }
        return false;
    }
}
