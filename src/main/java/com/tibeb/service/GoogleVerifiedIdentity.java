package com.tibeb.service;

import com.tibeb.domain.ValidationException;

/**
 * Verified identity claims extracted from a cryptographically validated Google OIDC ID token.
 */
public record GoogleVerifiedIdentity(
        String subject,
        String email,
        boolean emailVerified,
        String fullName
) {

    public GoogleVerifiedIdentity {
        subject = ValidationSupport.requireNonBlank(subject, "Google subject");
        email = ValidationSupport.normalizeAndValidateEmail(email);
        if (!emailVerified) {
            throw new ValidationException("Google account email address is not verified.");
        }
        fullName = fullName == null || fullName.trim().isEmpty()
                ? email.substring(0, email.indexOf('@'))
                : fullName.trim();
    }
}
