package com.tibeb.service;

import com.tibeb.domain.PersistenceException;
import com.tibeb.domain.ValidationException;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

/**
 * Salted PBKDF2WithHmacSHA256 password hashing and constant-time verification.
 * Format: pbkdf2_sha256$<iterations>$<salt_b64>$<hash_b64>
 */
public final class PasswordHasher {

    public static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    public static final String FORMAT_PREFIX = "pbkdf2_sha256";
    public static final int SALT_BYTES = 16;
    public static final int KEY_LENGTH_BITS = 256;
    public static final List<Integer> BENCHMARK_CANDIDATES = List.of(210_000, 310_000, 600_000);
    /**
     * Selected via Oracle JDK 24.0.2 benchmark across {210_000, 310_000, 600_000}:
     * on an idle desktop host, 310_000 (282.50 ms median) is the highest approved candidate
     * meeting the <= 350 ms interactive criterion (210_000 = 187.13 ms, 600_000 = 543.73 ms;
     * earlier heavily loaded multi-agent runs measured ~375-525 ms / ~485-755 ms / ~1,026-1,389 ms).
     */
    public static final int DEFAULT_ITERATIONS = 310_000;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int MAX_SUPPORTED_ITERATIONS = 5_000_000;

    private PasswordHasher() {
    }

    public static String hash(char[] password) {
        return hash(password, DEFAULT_ITERATIONS);
    }

    public static String hash(char[] password, int iterations) {
        if (password == null || password.length == 0) {
            throw new ValidationException("Password cannot be empty.");
        }
        if (iterations <= 0 || iterations > MAX_SUPPORTED_ITERATIONS) {
            throw new ValidationException("Unsupported PBKDF2 iteration count: " + iterations);
        }

        byte[] salt = new byte[SALT_BYTES];
        SECURE_RANDOM.nextBytes(salt);
        char[] copy = Arrays.copyOf(password, password.length);
        byte[] derived = null;
        try {
            derived = derive(copy, salt, iterations);
            return FORMAT_PREFIX + "$" + iterations + "$"
                    + Base64.getEncoder().encodeToString(salt) + "$"
                    + Base64.getEncoder().encodeToString(derived);
        } finally {
            Arrays.fill(copy, '\0');
            Arrays.fill(salt, (byte) 0);
            if (derived != null) {
                Arrays.fill(derived, (byte) 0);
            }
        }
    }

    public static boolean verify(char[] password, String encodedHash) {
        if (password == null || password.length == 0 || encodedHash == null || encodedHash.isBlank()) {
            return false;
        }
        String[] parts = encodedHash.split("\\$", -1);
        if (parts.length != 4 || !FORMAT_PREFIX.equals(parts[0])) {
            return false;
        }

        int iterations;
        byte[] salt;
        byte[] expected;
        try {
            iterations = Integer.parseInt(parts[1]);
            if (iterations <= 0 || iterations > MAX_SUPPORTED_ITERATIONS) {
                return false;
            }
            salt = Base64.getDecoder().decode(parts[2]);
            expected = Base64.getDecoder().decode(parts[3]);
        } catch (IllegalArgumentException ex) {
            return false;
        }

        if (salt.length != SALT_BYTES || expected.length != (KEY_LENGTH_BITS / 8)) {
            Arrays.fill(salt, (byte) 0);
            Arrays.fill(expected, (byte) 0);
            return false;
        }

        char[] copy = Arrays.copyOf(password, password.length);
        byte[] actual = null;
        try {
            actual = derive(copy, salt, iterations);
            return MessageDigest.isEqual(expected, actual);
        } finally {
            Arrays.fill(copy, '\0');
            Arrays.fill(salt, (byte) 0);
            Arrays.fill(expected, (byte) 0);
            if (actual != null) {
                Arrays.fill(actual, (byte) 0);
            }
        }
    }

    static byte[] derive(char[] password, byte[] salt, int iterations) {
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, KEY_LENGTH_BITS);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(ALGORITHM);
            return factory.generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException ex) {
            throw new PersistenceException("Failed to derive PBKDF2 password hash.", ex);
        } finally {
            spec.clearPassword();
        }
    }
}
