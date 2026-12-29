package com.tibeb.service;

import com.tibeb.domain.ValidationException;

import java.util.Locale;
import java.util.Set;

/**
 * Validates account passwords against the TIBEB password policy:
 * minimum 8 characters, rejects blank inputs, username/email reuse,
 * repeated characters, simple sequences (such as 12345678), and common passwords.
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 8;

    private static final Set<String> COMMON_PASSWORDS = Set.of(
            "password", "password1", "password12", "password123", "password1234",
            "passw0rd", "pass1234", "qwerty12", "qwerty123", "qwertyui", "qwertyuiop",
            "asdf1234", "admin123", "admin1234", "administrator", "welcome1", "welcome123",
            "letmein1", "iloveyou", "abc12345", "changeme", "trustno1",
            "football", "baseball", "superman", "sunshine", "princess",
            "dragon12", "tibeb123", "tibeb2026"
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
            throw new ValidationException("Password cannot match your email or username.");
        }
        if (isAllSameCharacter(password, bounds[0], bounds[1])) {
            throw new ValidationException("Password is too easy to guess. Avoid repeating a single character.");
        }
        if (isMonotonicSequence(password, bounds[0], bounds[1])) {
            throw new ValidationException("Password is too easy to guess. Avoid simple sequences like 12345678.");
        }
        if (isCommonPassword(password, bounds[0], bounds[1])) {
            throw new ValidationException("That password is too common or easy to guess. Choose a stronger password.");
        }
    }

    private static boolean isAllSameCharacter(char[] candidate, int start, int end) {
        char first = Character.toLowerCase(candidate[start]);
        for (int i = start + 1; i < end; i++) {
            if (Character.toLowerCase(candidate[i]) != first) {
                return false;
            }
        }
        return true;
    }

    private static boolean isMonotonicSequence(char[] candidate, int start, int end) {
        int len = end - start;
        if (len < 2) {
            return false;
        }
        boolean asc = true;
        boolean desc = true;
        for (int i = start + 1; i < end; i++) {
            int prev = Character.toLowerCase(candidate[i - 1]);
            int cur = Character.toLowerCase(candidate[i]);
            if (cur - prev != 1) {
                asc = false;
            }
            if (prev - cur != 1) {
                desc = false;
            }
            if (!asc && !desc) {
                return false;
            }
        }
        return true;
    }

    private static boolean isCommonPassword(char[] candidate, int start, int end) {
        String normalized = new String(candidate, start, end - start).toLowerCase(Locale.ROOT);
        return COMMON_PASSWORDS.contains(normalized);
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
}
