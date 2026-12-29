package com.tibeb.domain;

import java.time.Instant;
import java.util.Locale;

/**
 * Authorized system administrator account with persistent failed-login tracking.
 */
public class Administrator extends Person implements Identifiable {

    private String username;
    private String email;
    private boolean emailVerified;
    private String passwordHash;
    private boolean active;
    private int failedLoginAttempts;
    private Instant lockedUntil;

    public Administrator() {
        this.username = "";
        this.email = null;
        this.emailVerified = false;
        this.passwordHash = "";
        this.active = true;
        this.failedLoginAttempts = 0;
    }

    public Administrator(Long id, String username, String passwordHash, String fullName,
                         boolean active, int failedLoginAttempts, Instant lockedUntil,
                         Instant createdAt, Instant updatedAt) {
        this(id, username, null, false, passwordHash, fullName, active, failedLoginAttempts, lockedUntil, createdAt, updatedAt);
    }

    public Administrator(Long id, String username, String email, boolean emailVerified,
                         String passwordHash, String fullName,
                         boolean active, int failedLoginAttempts, Instant lockedUntil,
                         Instant createdAt, Instant updatedAt) {
        super(id, fullName, "", createdAt, updatedAt);
        this.username = safeTrim(username);
        this.email = normalizeOptionalEmail(email);
        this.emailVerified = emailVerified;
        this.passwordHash = passwordHash != null ? passwordHash : "";
        this.active = active;
        this.failedLoginAttempts = failedLoginAttempts;
        this.lockedUntil = lockedUntil;
    }

    private static String normalizeOptionalEmail(String email) {
        if (email == null) {
            return null;
        }
        String t = email.trim().toLowerCase(Locale.ROOT);
        return t.isEmpty() ? null : t;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        String trimmed = requireNonBlank(username, "Username");
        if (trimmed.length() < 3) {
            throw new ValidationException("Username must be at least 3 characters.");
        }
        this.username = trimmed;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = normalizeOptionalEmail(email);
    }

    public boolean isEmailVerified() {
        return emailVerified;
    }

    public void setEmailVerified(boolean emailVerified) {
        this.emailVerified = emailVerified;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = requireNonBlank(passwordHash, "Password hash");
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public int getFailedLoginAttempts() {
        return failedLoginAttempts;
    }

    public void setFailedLoginAttempts(int failedLoginAttempts) {
        if (failedLoginAttempts < 0) {
            throw new ValidationException("Failed login attempts cannot be negative.");
        }
        this.failedLoginAttempts = failedLoginAttempts;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    public void setLockedUntil(Instant lockedUntil) {
        this.lockedUntil = lockedUntil;
    }

    @Override
    public String getIdentityCode() {
        return username;
    }

    @Override
    public String getDisplayLabel() {
        return getFullName() + " (@" + username + ")";
    }

    @Override
    public void validate() {
        validatePersonFields();
        String trimmedUser = requireNonBlank(username, "Username");
        if (trimmedUser.length() < 3) {
            throw new ValidationException("Username must be at least 3 characters.");
        }
        requireNonBlank(passwordHash, "Password hash");
        if (failedLoginAttempts < 0) {
            throw new ValidationException("Failed login attempts cannot be negative.");
        }
    }
}
