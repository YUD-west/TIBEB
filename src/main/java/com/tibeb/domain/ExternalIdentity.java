package com.tibeb.domain;

import java.time.Instant;
import java.util.Locale;

/**
 * External federated identity link (for example Google OIDC sub) tied strictly to one account.
 */
public record ExternalIdentity(
        Long id,
        String provider,
        String subject,
        String email,
        boolean emailVerified,
        Long adminId,
        Long userId,
        Instant createdAt,
        Instant updatedAt
) {

    public static final String PROVIDER_GOOGLE = "GOOGLE";

    public ExternalIdentity {
        provider = provider == null ? "" : provider.trim().toUpperCase(Locale.ROOT);
        subject = subject == null ? "" : subject.trim();
        email = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        boolean validLink = (adminId != null && adminId > 0 && userId == null)
                || (userId != null && userId > 0 && adminId == null);
        if (!PROVIDER_GOOGLE.equals(provider)) {
            throw new ValidationException("Unsupported external identity provider: " + provider);
        }
        if (subject.isEmpty()) {
            throw new ValidationException("External identity subject is required.");
        }
        if (email.length() < 5 || !email_hasAt(email)) {
            throw new ValidationException("Verified email address is required for external identity linking.");
        }
        if (!emailVerified) {
            throw new ValidationException("External identity email must be verified before linking or login.");
        }
        if (!validLink) {
            throw new ValidationException("External identity must link to exactly one TIBEB account.");
        }
    }

    private static boolean email_hasAt(String email) {
        return email.indexOf('@') > 0 && email.indexOf('@') < email.length() - 1;
    }

    public AccountRole ownerRole() {
        return adminId != null ? AccountRole.ADMIN : AccountRole.USER;
    }

    public long ownerId() {
        return adminId != null ? adminId : userId;
    }
}
