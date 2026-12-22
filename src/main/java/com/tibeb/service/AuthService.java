package com.tibeb.service;

import com.tibeb.domain.Administrator;
import com.tibeb.domain.AuthorizationException;
import com.tibeb.domain.DuplicateOrConflictException;
import com.tibeb.domain.ValidationException;
import com.tibeb.persistence.AdministratorDao;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Application authentication, session lifecycle, persistent lockout, and administrator management.
 */
public class AuthService {

    public static final int MAX_FAILED_ATTEMPTS = 5;
    public static final Duration LOCKOUT_DURATION = Duration.ofMinutes(15);

    private final AdministratorDao administratorDao;
    private final Clock clock;
    private final Object sessionLock = new Object();
    private volatile AdminSummary currentAdmin;

    public AuthService(AdministratorDao administratorDao) {
        this(administratorDao, Clock.systemUTC());
    }

    AuthService(AdministratorDao administratorDao, Clock clock) {
        this.administratorDao = Objects.requireNonNull(administratorDao, "administratorDao");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public boolean hasAnyAdministrator() {
        return administratorDao.countAll() > 0L;
    }

    public Optional<AdminSummary> getCurrentAdmin() {
        return Optional.ofNullable(currentAdmin);
    }

    /**
     * Atomically creates the first administrator account when the database has zero administrators.
     * Clears the supplied password array regardless of outcome.
     */
    public AdminSummary createFirstAdministrator(String username, String fullName, char[] password) {
        try {
            Administrator admin = buildAdministratorEntity(username, fullName, password);
            Administrator saved = administratorDao.insertFirstIfEmpty(admin);
            return AdminSummary.from(saved);
        } finally {
            ValidationSupport.clearChars(password);
        }
    }

    /**
     * Authenticates an administrator, enforcing persistent 5-failure / 15-minute lockout.
     * Clears the supplied password array regardless of outcome.
     */
    public AdminSummary login(String username, char[] password) {
        try {
            String trimmedUsername = ValidationSupport.requireNonBlank(username, "Username");
            if (password == null || password.length == 0) {
                throw new ValidationException("Password is required.");
            }

            Administrator admin = administratorDao.findByUsername(trimmedUsername)
                    .orElseThrow(() -> new AuthorizationException("Invalid username or password."));

            if (!admin.isActive()) {
                throw new AuthorizationException("Administrator account is inactive.");
            }

            Instant now = clock.instant();
            Instant lockedUntil = admin.getLockedUntil();
            if (lockedUntil != null && now.isBefore(lockedUntil)) {
                long remainingSeconds = Math.max(1L, Duration.between(now, lockedUntil).getSeconds());
                long remainingMinutes = (remainingSeconds + 59L) / 60L;
                throw new AuthorizationException(
                        "Account is temporarily locked due to repeated failed attempts. Try again in "
                                + remainingMinutes + " minute(s) (" + remainingSeconds + "s remaining).");
            }

            if (!PasswordHasher.verify(password, admin.getPasswordHash())) {
                boolean cooldownExpired = lockedUntil != null && !now.isBefore(lockedUntil);
                int nextAttempts = cooldownExpired ? 1 : admin.getFailedLoginAttempts() + 1;
                Instant nextLockedUntil = nextAttempts >= MAX_FAILED_ATTEMPTS ? now.plus(LOCKOUT_DURATION) : null;
                administratorDao.recordFailedLogin(admin.getId(), nextAttempts, nextLockedUntil);
                if (nextLockedUntil != null) {
                    throw new AuthorizationException(
                            "Too many failed login attempts. Account locked for 15 minutes.");
                }
                throw new AuthorizationException("Invalid username or password.");
            }

            administratorDao.resetLoginFailures(admin.getId());
            Administrator authenticated = administratorDao.findById(admin.getId()).orElse(admin);
            authenticated.setFailedLoginAttempts(0);
            authenticated.setLockedUntil(null);
            AdminSummary summary = AdminSummary.from(authenticated);
            synchronized (sessionLock) {
                this.currentAdmin = summary;
            }
            return summary;
        } finally {
            ValidationSupport.clearChars(password);
        }
    }

    public void logout() {
        synchronized (sessionLock) {
            this.currentAdmin = null;
        }
    }

    /**
     * Confirms an authenticated and currently active administrator session against the database.
     */
    public AdminSummary requireAuthenticatedAdmin() {
        synchronized (sessionLock) {
            AdminSummary session = this.currentAdmin;
            if (session == null) {
                throw new AuthorizationException("Administrator authentication is required for this operation.");
            }
            Administrator live = administratorDao.findById(session.id()).orElse(null);
            if (live == null || !live.getUsername().equalsIgnoreCase(session.username()) || !live.isActive()) {
                this.currentAdmin = null;
                throw new AuthorizationException("Administrator session is no longer active.");
            }
            AdminSummary refreshed = AdminSummary.from(live);
            this.currentAdmin = refreshed;
            return refreshed;
        }
    }

    /**
     * Revalidates the in-memory session after database replacement without requiring the old session
     * to remain active in the restored database. Preserves session only if id, case-insensitive
     * username, and active flag all match; otherwise clears back to Visitor Mode.
     */
    public void revalidateCurrentSessionAfterRestore() {
        synchronized (sessionLock) {
            AdminSummary session = this.currentAdmin;
            if (session == null) {
                return;
            }
            Optional<Administrator> restored = administratorDao.findById(session.id());
            if (restored.isPresent()
                    && restored.get().getUsername().equalsIgnoreCase(session.username())
                    && restored.get().isActive()) {
                this.currentAdmin = AdminSummary.from(restored.get());
            } else {
                this.currentAdmin = null;
            }
        }
    }

    public List<AdminSummary> listAdministrators() {
        requireAuthenticatedAdmin();
        return administratorDao.findAll().stream()
                .map(AdminSummary::from)
                .toList();
    }

    public AdminSummary createAdministrator(String username, String fullName, char[] password) {
        try {
            requireAuthenticatedAdmin();
            Administrator admin = buildAdministratorEntity(username, fullName, password);
            return AdminSummary.from(administratorDao.insert(admin));
        } finally {
            ValidationSupport.clearChars(password);
        }
    }

    private static Administrator buildAdministratorEntity(String username, String fullName, char[] password) {
        String trimmedUsername = ValidationSupport.requireNonBlank(username, "Username");
        String trimmedFullName = ValidationSupport.requireNonBlank(fullName, "Full name");
        PasswordPolicy.validate(password, trimmedUsername);
        String passwordHash = PasswordHasher.hash(password);

        Administrator admin = new Administrator();
        admin.setUsername(trimmedUsername);
        admin.setFullName(trimmedFullName);
        admin.setPasswordHash(passwordHash);
        admin.setActive(true);
        admin.setFailedLoginAttempts(0);
        admin.setLockedUntil(null);
        return admin;
    }

    public AdminSummary updateAdminProfile(long adminId, String fullName) {
        requireAuthenticatedAdmin();
        long validId = ValidationSupport.requirePositiveId(adminId, "Administrator ID");
        String trimmedName = ValidationSupport.requireNonBlank(fullName, "Full name");
        administratorDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Administrator not found with id=" + validId));
        administratorDao.updateProfile(validId, trimmedName);
        Administrator updated = administratorDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Administrator not found with id=" + validId));
        AdminSummary summary = AdminSummary.from(updated);
        synchronized (sessionLock) {
            if (this.currentAdmin != null && this.currentAdmin.id() == validId) {
                this.currentAdmin = summary;
            }
        }
        return summary;
    }

    public AdminSummary setAdminActive(long adminId, boolean active) {
        requireAuthenticatedAdmin();
        long validId = ValidationSupport.requirePositiveId(adminId, "Administrator ID");
        Administrator target = administratorDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Administrator not found with id=" + validId));
        if (!active && target.isActive() && administratorDao.countActive() <= 1L) {
            throw new DuplicateOrConflictException("Cannot deactivate the last active administrator.");
        }
        administratorDao.updateActive(validId, active);
        Administrator updated = administratorDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Administrator not found with id=" + validId));
        AdminSummary summary = AdminSummary.from(updated);
        synchronized (sessionLock) {
            if (this.currentAdmin != null && this.currentAdmin.id() == validId) {
                if (active) {
                    this.currentAdmin = summary;
                } else {
                    this.currentAdmin = null;
                }
            }
        }
        return summary;
    }

    public void changePassword(char[] currentPassword, char[] newPassword) {
        try {
            AdminSummary session = requireAuthenticatedAdmin();
            if (currentPassword == null || currentPassword.length == 0) {
                throw new ValidationException("Current password is required.");
            }
            Administrator dbAdmin = administratorDao.findById(session.id())
                    .orElseThrow(() -> new AuthorizationException("Administrator account no longer exists."));
            if (!PasswordHasher.verify(currentPassword, dbAdmin.getPasswordHash())) {
                throw new AuthorizationException("Current password is incorrect.");
            }
            PasswordPolicy.validate(newPassword, dbAdmin.getUsername());
            String newHash = PasswordHasher.hash(newPassword);
            administratorDao.updatePasswordHash(dbAdmin.getId(), newHash);
            administratorDao.findById(dbAdmin.getId()).ifPresent(updated -> {
                synchronized (sessionLock) {
                    if (this.currentAdmin != null && this.currentAdmin.id() == updated.getId()) {
                        this.currentAdmin = AdminSummary.from(updated);
                    }
                }
            });
        } finally {
            ValidationSupport.clearChars(currentPassword, newPassword);
        }
    }
}
