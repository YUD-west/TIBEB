package com.tibeb.service;

import com.tibeb.domain.UserAccount;

import java.time.Instant;
import java.util.Objects;

/**
 * Sanitized read-only normal user summary omitting password hash material.
 */
public record UserSummary(
        long id,
        String email,
        String fullName,
        boolean emailVerified,
        boolean hasLocalPassword,
        boolean googleLinked,
        boolean active,
        int failedLoginAttempts,
        Instant lockedUntil,
        Instant createdAt,
        Instant updatedAt
) {

    public static UserSummary from(UserAccount user, boolean googleLinked) {
        Objects.requireNonNull(user, "user");
        if (user.getId() == null || user.getId() <= 0L) {
            throw new IllegalArgumentException("User account must have a positive persisted id.");
        }
        return new UserSummary(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.isEmailVerified(),
                user.hasLocalPassword(),
                googleLinked,
                user.isActive(),
                user.getFailedLoginAttempts(),
                user.getLockedUntil(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }
}
