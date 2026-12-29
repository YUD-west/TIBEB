package com.tibeb.persistence;

import com.tibeb.domain.ExternalIdentity;
import com.tibeb.domain.UserAccount;

import java.util.Optional;

/**
 * Persistence operations for linked external federated identities (Google subject links).
 */
public interface ExternalIdentityDao {

    Optional<ExternalIdentity> findByProviderAndSubject(String provider, String subject);

    Optional<ExternalIdentity> findByAdminId(String provider, long adminId);

    Optional<ExternalIdentity> findByUserId(String provider, long userId);

    ExternalIdentity insert(ExternalIdentity identity);

    /**
     * Atomically creates a passwordless ordinary user account and links its verified Google identity.
     */
    ExternalIdentity createUserAndLink(UserAccount newUser, String provider, String subject, String verifiedEmail);

    int deleteByAdminId(String provider, long adminId);

    int deleteByUserId(String provider, long userId);
}
