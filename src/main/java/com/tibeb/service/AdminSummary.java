package com.tibeb.service;

import com.tibeb.domain.Administrator;

import java.time.Instant;
import java.util.Objects;

/**
 * Sanitized read-only administrator summary omitting any password hash material.
 */
public record AdminSummary(
        long id,
        String username,
        String email,
        String fullName,
        boolean emailVerified,
        boolean googleLinked,
        boolean active,
        int failedLoginAttempts,
        Instant lockedUntil,
        Instant createdAt,
        Instant updatedAt
) {

    public AdminSummary(long id, String username, String fullName,
                        boolean active, int failedLoginAttempts, Instant lockedUntil,
                        Instant createdAt, Instant updatedAt) {
        this(id, username, "", fullName, false, false, active, failedLoginAttempts, lockedUntil, createdAt, updatedAt);
    }

    public static AdminSummary from(Administrator admin) {
        return from(admin, false);
    }

    public static AdminSummary from(Administrator admin, boolean googleLinked) {
        Objects.requireNonNull(admin, "admin");
        if (admin.getId() == null || admin.getId() <= 0L) {
            throw new IllegalArgumentException("Administrator must have a positive persisted id.");
        }
        return new AdminSummary(
                admin.getId(),
                admin.getUsername(),
                admin.getEmail() != null ? admin.getEmail() : "",
                admin.getFullName(),
                admin.isEmailVerified(),
                googleLinked,
                admin.isActive(),
                admin.getFailedLoginAttempts(),
                admin.getLockedUntil(),
                admin.getCreatedAt(),
                admin.getUpdatedAt()
        );
    }
}
