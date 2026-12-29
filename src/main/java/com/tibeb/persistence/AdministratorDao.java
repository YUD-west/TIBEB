package com.tibeb.persistence;

import com.tibeb.domain.Administrator;

import java.time.Instant;
import java.util.Optional;

/**
 * Persistence operations for authorized administrator accounts and login lockout state.
 */
public interface AdministratorDao extends Dao<Administrator, Long> {

    long countAll();

    long countActive();

    Administrator insert(Administrator administrator);

    /**
     * Atomically creates the initial administrator account if and only if no administrators exist.
     *
     * @throws com.tibeb.domain.DuplicateOrConflictException if any administrator already exists
     */
    Administrator insertFirstIfEmpty(Administrator administrator);

    void updateProfile(long adminId, String fullName);

    void updateEmail(long adminId, String email, boolean emailVerified);

    void updatePasswordHash(long adminId, String newPasswordHash);

    void updateActive(long adminId, boolean active);

    void recordFailedLogin(long adminId, int attempts, Instant lockedUntil);

    void resetLoginFailures(long adminId);

    Optional<Administrator> findByUsername(String username);

    Optional<Administrator> findByEmail(String email);
}
