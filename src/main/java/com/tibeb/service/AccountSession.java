package com.tibeb.service;

import com.tibeb.domain.AccountRole;

import java.time.Instant;
import java.util.Objects;

/**
 * Sanitized authenticated account session exposing role, email, and identity metadata
 * without password hashes or OAuth token material.
 */
public record AccountSession(
        long id,
        AccountRole role,
        String email,
        String username,
        String fullName,
        boolean emailVerified,
        boolean hasLocalPassword,
        boolean googleLinked,
        String googleEmail,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {

    public AccountSession {
        Objects.requireNonNull(role, "role");
        fullName = fullName == null ? "" : fullName;
        email = email == null ? "" : email;
        username = username == null ? "" : username;
        googleEmail = googleEmail == null ? "" : googleEmail;
    }

    public boolean isAdmin() {
        return role == AccountRole.ADMIN;
    }

    public String preferredIdentifierLabel() {
        return !email.isBlank() ? email : username;
    }
}
