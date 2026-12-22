package com.tibeb.domain;

import java.time.Instant;

/**
 * Authorized system administrator account with persistent failed-login tracking.
 */
public class Administrator extends Person implements Identifiable {

    private String username;
    private String passwordHash;
    private boolean active;
    private int failedLoginAttempts;
    private Instant lockedUntil;

    public Administrator() {
        this.username = "";
        this.passwordHash = "";
        this.active = true;
        this.failedLoginAttempts = 0;
    }

    public Administrator(Long id, String username, String passwordHash, String fullName,
                         boolean active, int failedLoginAttempts, Instant lockedUntil,
                         Instant createdAt, Instant updatedAt) {
        super(id, fullName, "", createdAt, updatedAt);
        this.username = safeTrim(username);
        this.passwordHash = passwordHash != null ? passwordHash : "";
        this.active = active;
        this.failedLoginAttempts = failedLoginAttempts;
        this.lockedUntil = lockedUntil;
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
