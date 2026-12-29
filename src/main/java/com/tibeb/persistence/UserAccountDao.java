package com.tibeb.persistence;

import com.tibeb.domain.UserAccount;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Persistence operations for ordinary registered TIBEB user accounts.
 */
public interface UserAccountDao extends Dao<UserAccount, Long> {

    UserAccount insert(UserAccount user);

    Optional<UserAccount> findById(Long id);

    Optional<UserAccount> findByEmail(String email);

    List<UserAccount> findAll();

    void updateProfile(long userId, String fullName);

    void updateEmail(long userId, String email, boolean emailVerified);

    void updatePasswordHash(long userId, String newPasswordHash);

    void updateActive(long userId, boolean active);

    void recordFailedLogin(long userId, int attempts, Instant lockedUntil);

    void resetLoginFailures(long userId);
}
