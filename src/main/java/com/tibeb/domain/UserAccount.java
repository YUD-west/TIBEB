package com.tibeb.domain;

import java.time.Instant;
import java.util.Locale;

/**
 * Registered ordinary TIBEB user account. Database constraints guarantee role remains USER.
 */
public class UserAccount extends Person implements Identifiable {

    private String email;
    private String passwordHash;
    private AccountRole role;
    private boolean emailVerified;
    private boolean active;
    private int failedLoginAttempts;
    private Instant lockedUntil;

    public UserAccount() {
        this.email = "";
        this.role = AccountRole.USER;
        this.active = true;
        this.failedLoginAttempts = 0;
    }

    public UserAccount(Long id, String email, String passwordHash, String fullName,
                       boolean emailVerified, boolean active, int failedLoginAttempts,
                       Instant lockedUntil, Instant createdAt, Instant updatedAt) {
        super(id, fullName, "", createdAt, updatedAt);
        this.email = safeTrim(email).toLowerCase(Locale.ROOT);
        this.passwordHash = passwordHash != null && !passwordHash.isBlank() ? passwordHash : null;
        this.role = AccountRole.USER;
        this.emailVerified = emailVerified;
        this.active = active;
        this.failedLoginAttempts = failedLoginAttempts;
        this.lockedUntil = lockedUntil;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = requireNonBlank(email, "Email address").toLowerCase(Locale.ROOT);
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash != null && !passwordHash.isBlank() ? passwordHash : null;
    }

    public boolean hasLocalPassword() {
        return passwordHash != null && !passwordHash.isBlank();
    }

    public AccountRole getRole() {
        return role;
    }

    public boolean isEmailVerified() {
        return emailVerified;
    }

    public void setEmailVerified(boolean emailVerified) {
        this.emailVerified = emailVerified;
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
        return email;
    }

    @Override
    public String getDisplayLabel() {
        return getFullName() + " (" + email + ")";
    }

    @Override
    public void validate() {
        validatePersonFields();
        String trimmedEmail = requireNonBlank(email, "Email address");
        if (trimmedEmail.length() < 5 || !trimmedEmail.contains("@")) {
            throw new ValidationException("Please enter a valid email address.");
        }
        if (failedLoginAttempts < 0) {
            throw new ValidationException("Failed login attempts cannot be negative.");
        }
    }
}
