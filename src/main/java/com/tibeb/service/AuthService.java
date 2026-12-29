package com.tibeb.service;

import com.tibeb.domain.AccountRole;
import com.tibeb.domain.Administrator;
import com.tibeb.domain.AuthorizationException;
import com.tibeb.domain.DuplicateOrConflictException;
import com.tibeb.domain.ExternalIdentity;
import com.tibeb.domain.UserAccount;
import com.tibeb.domain.ValidationException;
import com.tibeb.persistence.AdministratorDao;
import com.tibeb.persistence.ExternalIdentityDao;
import com.tibeb.persistence.UserAccountDao;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Unified TIBEB authentication, role-separation, lockout, account management,
 * and Google OIDC/PKCE identity resolution service.
 */
public class AuthService {

    public static final int MAX_FAILED_ATTEMPTS = 5;
    public static final Duration LOCKOUT_DURATION = Duration.ofMinutes(15);

    private final AdministratorDao administratorDao;
    private final UserAccountDao userAccountDao;
    private final ExternalIdentityDao externalIdentityDao;
    private final GoogleAuthService googleAuthService;
    private final Clock clock;
    private final Object sessionLock = new Object();
    private volatile AccountSession currentSession;

    public AuthService(AdministratorDao administratorDao) {
        this(administratorDao, null, null, null, Clock.systemUTC());
    }

    AuthService(AdministratorDao administratorDao, Clock clock) {
        this(administratorDao, null, null, null, clock);
    }

    public AuthService(AdministratorDao administratorDao,
                       UserAccountDao userAccountDao,
                       ExternalIdentityDao externalIdentityDao,
                       GoogleAuthService googleAuthService) {
        this(administratorDao, userAccountDao, externalIdentityDao, googleAuthService, Clock.systemUTC());
    }

    public AuthService(AdministratorDao administratorDao,
                       UserAccountDao userAccountDao,
                       ExternalIdentityDao externalIdentityDao,
                       GoogleAuthService googleAuthService,
                       Clock clock) {
        this.administratorDao = Objects.requireNonNull(administratorDao, "administratorDao");
        this.userAccountDao = userAccountDao;
        this.externalIdentityDao = externalIdentityDao;
        this.googleAuthService = googleAuthService;
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public boolean hasAnyAdministrator() {
        return administratorDao.countAll() > 0L;
    }

    public Optional<AccountSession> getCurrentSession() {
        return Optional.ofNullable(currentSession);
    }

    public Optional<AdminSummary> getCurrentAdmin() {
        AccountSession s = currentSession;
        if (s == null || !s.isAdmin()) {
            return Optional.empty();
        }
        return Optional.of(new AdminSummary(
                s.id(), s.username(), s.email(), s.fullName(),
                s.emailVerified(), s.googleLinked(), s.active(),
                0, null, s.createdAt(), s.updatedAt()));
    }

    public boolean isGoogleConfigured() {
        return googleAuthService != null && googleAuthService.isConfigured();
    }

    public String getGoogleConfigurationHelp() {
        return googleAuthService != null
                ? googleAuthService.getConfigurationSummary()
                : "Google Sign-In is not configured in this context.";
    }

    // ------------------------------------------------------------------
    // First-Run Administrator & Normal User Registration
    // ------------------------------------------------------------------

    /**
     * First-run administrator creation requiring Full Name + valid Email + Password.
     */
    public AdminSummary createFirstAdministratorWithEmail(String fullName, String email, char[] password) {
        try {
            String validEmail = ValidationSupport.normalizeAndValidateEmail(email);
            Administrator admin = buildAdministratorEntity(validEmail, validEmail, fullName, password);
            ensureEmailUnused(validEmail, null, null);
            Administrator saved = administratorDao.insertFirstIfEmpty(admin);
            return AdminSummary.from(saved, false);
        } finally {
            ValidationSupport.clearChars(password);
        }
    }

    /**
     * Preserves compatibility with existing internal callers/tests that pass username/fullName/password.
     * If username contains '@', validates it as an email and populates administrators.email as well.
     */
    public AdminSummary createFirstAdministrator(String username, String fullName, char[] password) {
        try {
            String trimmedUsername = ValidationSupport.requireNonBlank(username, "Username");
            String normalizedEmail = trimmedUsername.contains("@")
                    ? ValidationSupport.normalizeAndValidateEmail(trimmedUsername)
                    : null;
            Administrator admin = buildAdministratorEntity(trimmedUsername, normalizedEmail, fullName, password);
            if (normalizedEmail != null) {
                ensureEmailUnused(normalizedEmail, null, null);
            }
            Administrator saved = administratorDao.insertFirstIfEmpty(admin);
            return AdminSummary.from(saved, false);
        } finally {
            ValidationSupport.clearChars(password);
        }
    }

    /**
     * Registers an ordinary TIBEB user account (role is strictly USER).
     * Never grants administrator privileges.
     */
    public UserSummary registerUser(String fullName, String email, char[] password) {
        requireUserPersistence();
        try {
            String trimmedName = ValidationSupport.requireNonBlank(fullName, "Full name");
            String validEmail = ValidationSupport.normalizeAndValidateEmail(email);
            PasswordPolicy.validate(password, validEmail);
            ensureEmailUnused(validEmail, null, null);

            UserAccount user = new UserAccount();
            user.setFullName(trimmedName);
            user.setEmail(validEmail);
            user.setPasswordHash(PasswordHasher.hash(password));
            user.setEmailVerified(false);
            user.setActive(true);
            UserAccount saved = userAccountDao.insert(user);
            return UserSummary.from(saved, false);
        } finally {
            ValidationSupport.clearChars(password);
        }
    }

    public AccountSession registerUserAndSignIn(String fullName, String email, char[] password) {
        try {
            UserSummary registered = registerUser(fullName, email, password);
            UserAccount fresh = userAccountDao.findById(registered.id())
                    .orElseThrow(() -> new AuthorizationException("Registered account could not be loaded."));
            AccountSession session = buildUserSession(fresh);
            synchronized (sessionLock) {
                this.currentSession = session;
            }
            return session;
        } finally {
            ValidationSupport.clearChars(password);
        }
    }

    // ------------------------------------------------------------------
    // Unified Sign-In (Email or Legacy Admin Username + Lockout)
    // ------------------------------------------------------------------

    public AccountSession signIn(String emailOrUsername, char[] password) {
        try {
            String identifier = ValidationSupport.requireNonBlank(emailOrUsername, "Email or username");
            if (password == null || password.length == 0) {
                throw new ValidationException("Password is required.");
            }

            Optional<Administrator> adminOpt = lookupAdministratorByIdentifier(identifier);
            if (adminOpt.isPresent()) {
                return authenticateAdministrator(adminOpt.get(), password);
            }

            if (userAccountDao != null) {
                String normEmail = identifier.toLowerCase(Locale.ROOT);
                Optional<UserAccount> userOpt = userAccountDao.findByEmail(normEmail);
                if (userOpt.isPresent()) {
                    return authenticateUserAccount(userOpt.get(), password);
                }
            }
            throw new AuthorizationException("Invalid email/username or password.");
        } finally {
            ValidationSupport.clearChars(password);
        }
    }

    /**
     * Authenticates an administrator account cleanly (rejects non-admin accounts).
     */
    public AdminSummary login(String usernameOrEmail, char[] password) {
        AccountSession session = signIn(usernameOrEmail, password);
        if (!session.isAdmin()) {
            logout();
            throw new AuthorizationException("Administrator privileges are required.");
        }
        return getCurrentAdmin().orElseThrow(() -> new AuthorizationException("Administrator session invalid."));
    }

    private Optional<Administrator> lookupAdministratorByIdentifier(String identifier) {
        String trimmed = identifier.trim();
        Optional<Administrator> byEmail = administratorDao.findByEmail(trimmed);
        if (byEmail.isPresent()) {
            return byEmail;
        }
        return administratorDao.findByUsername(trimmed);
    }

    private AccountSession authenticateAdministrator(Administrator admin, char[] password) {
        verifyPasswordWithLockout(
                admin.isActive(),
                "Administrator account is inactive.",
                admin.getPasswordHash(),
                admin.getFailedLoginAttempts(),
                admin.getLockedUntil(),
                password,
                (attempts, lockedUntil) -> administratorDao.recordFailedLogin(admin.getId(), attempts, lockedUntil),
                () -> administratorDao.resetLoginFailures(admin.getId()));
        Administrator fresh = administratorDao.findById(admin.getId()).orElse(admin);
        fresh.setFailedLoginAttempts(0);
        fresh.setLockedUntil(null);
        AccountSession session = buildAdminSession(fresh);
        synchronized (sessionLock) {
            this.currentSession = session;
        }
        return session;
    }

    private AccountSession authenticateUserAccount(UserAccount user, char[] password) {
        verifyPasswordWithLockout(
                user.isActive(),
                "User account is inactive.",
                user.getPasswordHash(),
                user.getFailedLoginAttempts(),
                user.getLockedUntil(),
                password,
                (attempts, lockedUntil) -> userAccountDao.recordFailedLogin(user.getId(), attempts, lockedUntil),
                () -> userAccountDao.resetLoginFailures(user.getId()));
        UserAccount fresh = userAccountDao.findById(user.getId()).orElse(user);
        fresh.setFailedLoginAttempts(0);
        fresh.setLockedUntil(null);
        AccountSession session = buildUserSession(fresh);
        synchronized (sessionLock) {
            this.currentSession = session;
        }
        return session;
    }

    @FunctionalInterface
    private interface LockoutRecorder {
        void record(int attempts, Instant lockedUntil);
    }

    private void verifyPasswordWithLockout(boolean active,
                                           String inactiveMessage,
                                           String passwordHash,
                                           int failedAttempts,
                                           Instant lockedUntil,
                                           char[] candidatePassword,
                                           LockoutRecorder failureRecorder,
                                           Runnable failureReset) {
        if (!active) {
            throw new AuthorizationException(inactiveMessage);
        }
        if (passwordHash == null || passwordHash.isBlank()) {
            throw new AuthorizationException(
                    "This account uses Google Sign-In and does not have a local password yet. Sign in with Google and set a password in Account Info.");
        }

        Instant now = clock.instant();
        if (lockedUntil != null && now.isBefore(lockedUntil)) {
            long remainingSeconds = Math.max(1L, Duration.between(now, lockedUntil).getSeconds());
            long remainingMinutes = (remainingSeconds + 59L) / 60L;
            throw new AuthorizationException(
                    "Account is temporarily locked due to repeated failed attempts. Try again in "
                            + remainingMinutes + " minute(s) (" + remainingSeconds + "s remaining).");
        }

        if (!PasswordHasher.verify(candidatePassword, passwordHash)) {
            boolean cooldownExpired = lockedUntil != null && !now.isBefore(lockedUntil);
            int nextAttempts = cooldownExpired ? 1 : failedAttempts + 1;
            Instant nextLockedUntil = nextAttempts >= MAX_FAILED_ATTEMPTS ? now.plus(LOCKOUT_DURATION) : null;
            failureRecorder.record(nextAttempts, nextLockedUntil);
            if (nextLockedUntil != null) {
                throw new AuthorizationException(
                        "Too many failed login attempts. Account locked for 15 minutes.");
            }
            throw new AuthorizationException("Invalid email/username or password.");
        }
        failureReset.run();
    }

    public void logout() {
        synchronized (sessionLock) {
            this.currentSession = null;
        }
    }

    // ------------------------------------------------------------------
    // Live Session Validation & Post-Restore Recovery
    // ------------------------------------------------------------------

    public AccountSession requireAuthenticatedAccount() {
        synchronized (sessionLock) {
            AccountSession session = this.currentSession;
            if (session == null) {
                throw new AuthorizationException("Please sign in first to access your account.");
            }
            if (session.isAdmin()) {
                Administrator live = administratorDao.findById(session.id()).orElse(null);
                if (live == null || !live.isActive()) {
                    this.currentSession = null;
                    throw new AuthorizationException("Administrator session is no longer active.");
                }
                AccountSession refreshed = buildAdminSession(live);
                this.currentSession = refreshed;
                return refreshed;
            }
            requireUserPersistence();
            UserAccount live = userAccountDao.findById(session.id()).orElse(null);
            if (live == null || !live.isActive()) {
                this.currentSession = null;
                throw new AuthorizationException("User session is no longer active.");
            }
            AccountSession refreshed = buildUserSession(live);
            this.currentSession = refreshed;
            return refreshed;
        }
    }

    public AdminSummary requireAuthenticatedAdmin() {
        AccountSession verified = requireAuthenticatedAccount();
        if (!verified.isAdmin()) {
            throw new AuthorizationException("Administrator privileges are required for this operation.");
        }
        return getCurrentAdmin().orElseThrow(
                () -> new AuthorizationException("Administrator authentication is required for this operation."));
    }

    public void revalidateCurrentSessionAfterRestore() {
        synchronized (sessionLock) {
            AccountSession session = this.currentSession;
            if (session == null) {
                return;
            }
            if (session.isAdmin()) {
                Optional<Administrator> restored = administratorDao.findById(session.id());
                if (restored.isPresent()
                        && restored.get().getUsername().equalsIgnoreCase(session.username())
                        && restored.get().isActive()) {
                    this.currentSession = buildAdminSession(restored.get());
                } else {
                    this.currentSession = null;
                }
                return;
            }
            if (userAccountDao == null) {
                this.currentSession = null;
                return;
            }
            Optional<UserAccount> restoredUser = userAccountDao.findById(session.id());
            if (restoredUser.isPresent()
                    && restoredUser.get().getEmail().equalsIgnoreCase(session.email())
                    && restoredUser.get().isActive()) {
                this.currentSession = buildUserSession(restoredUser.get());
            } else {
                this.currentSession = null;
            }
        }
    }

    // ------------------------------------------------------------------
    // Self-Service Account Management (Both ADMIN and USER)
    // ------------------------------------------------------------------

    public AccountSession updateOwnAccountProfile(String fullName, String newEmail) {
        return updateOwnAccountProfile(fullName, newEmail, null);
    }

    public AccountSession updateOwnAccountProfile(String fullName, String newEmail, char[] currentPasswordIfSupplied) {
        try {
            AccountSession session = requireAuthenticatedAccount();
            String trimmedName = ValidationSupport.requireNonBlank(fullName, "Full name");
            String trimmedNewEmail = newEmail == null ? "" : newEmail.trim();
            boolean hasPasswordProof = currentPasswordIfSupplied != null && currentPasswordIfSupplied.length > 0;

            if (session.isAdmin()) {
                Administrator live = administratorDao.findById(session.id())
                        .orElseThrow(() -> new AuthorizationException("Administrator account no longer exists."));
                String currentEmail = live.getEmail() == null ? "" : live.getEmail();
                boolean emailChanged = !trimmedNewEmail.equalsIgnoreCase(currentEmail);
                if (emailChanged) {
                    String validEmail = ValidationSupport.normalizeAndValidateEmail(trimmedNewEmail);
                    if (hasPasswordProof) {
                        verifyCurrentPasswordForSensitiveChange(live.getPasswordHash(), currentPasswordIfSupplied);
                    }
                    ensureEmailUnused(validEmail, live.getId(), null);
                    administratorDao.updateEmail(live.getId(), validEmail, false);
                }
                administratorDao.updateProfile(live.getId(), trimmedName);
                AccountSession updated = buildAdminSession(administratorDao.findById(live.getId()).orElse(live));
                synchronized (sessionLock) {
                    this.currentSession = updated;
                }
                return updated;
            }

            requireUserPersistence();
            UserAccount liveUser = userAccountDao.findById(session.id())
                    .orElseThrow(() -> new AuthorizationException("User account no longer exists."));
            String validEmail = ValidationSupport.normalizeAndValidateEmail(trimmedNewEmail);
            boolean emailChanged = !validEmail.equalsIgnoreCase(liveUser.getEmail());
            if (emailChanged) {
                if (hasPasswordProof && liveUser.hasLocalPassword()) {
                    verifyCurrentPasswordForSensitiveChange(liveUser.getPasswordHash(), currentPasswordIfSupplied);
                }
                ensureEmailUnused(validEmail, null, liveUser.getId());
                userAccountDao.updateEmail(liveUser.getId(), validEmail, false);
            }
            userAccountDao.updateProfile(liveUser.getId(), trimmedName);
            AccountSession updated = buildUserSession(userAccountDao.findById(liveUser.getId()).orElse(liveUser));
            synchronized (sessionLock) {
                this.currentSession = updated;
            }
            return updated;
        } finally {
            ValidationSupport.clearChars(currentPasswordIfSupplied);
        }
    }

    public void changePassword(char[] currentPassword, char[] newPassword) {
        try {
            AccountSession session = requireAuthenticatedAccount();
            if (session.isAdmin()) {
                Administrator dbAdmin = administratorDao.findById(session.id())
                        .orElseThrow(() -> new AuthorizationException("Administrator account no longer exists."));
                verifyCurrentPasswordForSensitiveChange(dbAdmin.getPasswordHash(), currentPassword);
                String policyTarget = !session.email().isBlank() ? session.email() : dbAdmin.getUsername();
                PasswordPolicy.validate(newPassword, policyTarget);
                if (!dbAdmin.getUsername().isBlank() && !dbAdmin.getUsername().equalsIgnoreCase(policyTarget)) {
                    PasswordPolicy.validate(newPassword, dbAdmin.getUsername());
                }
                administratorDao.updatePasswordHash(dbAdmin.getId(), PasswordHasher.hash(newPassword));
                refreshCurrentSessionIfMatches(AccountRole.ADMIN, dbAdmin.getId());
                return;
            }

            requireUserPersistence();
            UserAccount dbUser = userAccountDao.findById(session.id())
                    .orElseThrow(() -> new AuthorizationException("User account no longer exists."));
            if (dbUser.hasLocalPassword()) {
                verifyCurrentPasswordForSensitiveChange(dbUser.getPasswordHash(), currentPassword);
            }
            PasswordPolicy.validate(newPassword, dbUser.getEmail());
            userAccountDao.updatePasswordHash(dbUser.getId(), PasswordHasher.hash(newPassword));
            refreshCurrentSessionIfMatches(AccountRole.USER, dbUser.getId());
        } finally {
            ValidationSupport.clearChars(currentPassword, newPassword);
        }
    }

    public void setLocalPassword(char[] newPassword) {
        try {
            AccountSession session = requireAuthenticatedAccount();
            if (session.isAdmin()) {
                throw new ValidationException("Administrators must change passwords via Change Password.");
            }
            requireUserPersistence();
            UserAccount dbUser = userAccountDao.findById(session.id())
                    .orElseThrow(() -> new AuthorizationException("User account no longer exists."));
            if (dbUser.hasLocalPassword()) {
                throw new ValidationException("A local password is already set. Use Change Password instead.");
            }
            PasswordPolicy.validate(newPassword, dbUser.getEmail());
            userAccountDao.updatePasswordHash(dbUser.getId(), PasswordHasher.hash(newPassword));
            refreshCurrentSessionIfMatches(AccountRole.USER, dbUser.getId());
        } finally {
            ValidationSupport.clearChars(newPassword);
        }
    }

    // ------------------------------------------------------------------
    // Google OAuth / OIDC Identity Flows
    // ------------------------------------------------------------------

    public AccountSession signInWithGoogle(GoogleAuthService.CancelHandle cancelHandle) {
        if (googleAuthService == null) {
            throw new ValidationException("Google Sign-In is not configured.");
        }
        GoogleVerifiedIdentity identity = googleAuthService.authenticate(cancelHandle);
        return authenticateWithGoogleIdentity(identity);
    }

    /**
     * Resolves a cryptographically verified Google OIDC identity against TIBEB accounts.
     * Enforces strict email_verified=true, subject lookup priority, zero auto-merge of existing
     * unlinked local accounts, and USER role assignment on new registrations.
     */
    public AccountSession authenticateWithGoogleIdentity(GoogleVerifiedIdentity identity) {
        Objects.requireNonNull(identity, "identity");
        requireGooglePersistence();
        if (!identity.emailVerified()) {
            throw new AuthorizationException("Google account email must be verified.");
        }

        Optional<ExternalIdentity> existingLink = externalIdentityDao.findByProviderAndSubject(
                ExternalIdentity.PROVIDER_GOOGLE, identity.subject());
        if (existingLink.isPresent()) {
            ExternalIdentity link = existingLink.get();
            if (link.ownerRole() == AccountRole.ADMIN) {
                Administrator admin = administratorDao.findById(link.ownerId())
                        .orElseThrow(() -> new AuthorizationException("Linked administrator account no longer exists."));
                if (!admin.isActive()) {
                    throw new AuthorizationException("Administrator account is inactive.");
                }
                AccountSession session = buildAdminSession(admin);
                synchronized (sessionLock) {
                    this.currentSession = session;
                }
                return session;
            }
            UserAccount user = userAccountDao.findById(link.ownerId())
                    .orElseThrow(() -> new AuthorizationException("Linked user account no longer exists."));
            if (!user.isActive()) {
                throw new AuthorizationException("User account is inactive.");
            }
            AccountSession session = buildUserSession(user);
            synchronized (sessionLock) {
                this.currentSession = session;
            }
            return session;
        }

        // Prevent unauthenticated pre-hijacking/merging with existing local accounts
        if (administratorDao.findByEmail(identity.email()).isPresent()
                || userAccountDao.findByEmail(identity.email()).isPresent()) {
            throw new AuthorizationException(
                    "An existing TIBEB account uses " + identity.email()
                            + ". Sign in with your TIBEB password first, then link your Google account inside Account Info.");
        }

        // Public Google registration creates a normal USER only (never ADMIN)
        UserAccount newUser = new UserAccount();
        newUser.setEmail(identity.email());
        newUser.setFullName(identity.fullName());
        newUser.setPasswordHash(null);
        newUser.setEmailVerified(true);
        newUser.setActive(true);
        ExternalIdentity savedLink = externalIdentityDao.createUserAndLink(
                newUser, ExternalIdentity.PROVIDER_GOOGLE, identity.subject(), identity.email());
        UserAccount savedUser = userAccountDao.findById(savedLink.ownerId()).orElse(newUser);
        AccountSession session = buildUserSession(savedUser);
        synchronized (sessionLock) {
            this.currentSession = session;
        }
        return session;
    }

    public AccountSession linkCurrentAccountWithGoogle(GoogleAuthService.CancelHandle cancelHandle) {
        return linkCurrentAccountWithGoogle(cancelHandle, null);
    }

    public AccountSession linkCurrentAccountWithGoogle(GoogleAuthService.CancelHandle cancelHandle, char[] confirmPassword) {
        if (googleAuthService == null) {
            ValidationSupport.clearChars(confirmPassword);
            throw new ValidationException("Google Sign-In is not configured.");
        }
        try {
            AccountSession session = requireAuthenticatedAccount();
            verifyBeforeGoogleLinkOrUnlink(session, confirmPassword, false);
            GoogleVerifiedIdentity verified = googleAuthService.authenticate(cancelHandle);
            return associateGoogleIdentityToCurrentAccount(verified, null, true);
        } finally {
            ValidationSupport.clearChars(confirmPassword);
        }
    }

    public AccountSession associateGoogleIdentityToCurrentAccount(GoogleVerifiedIdentity identity, char[] confirmPassword) {
        return associateGoogleIdentityToCurrentAccount(identity, confirmPassword, false);
    }

    private AccountSession associateGoogleIdentityToCurrentAccount(GoogleVerifiedIdentity identity,
                                                                     char[] confirmPassword,
                                                                     boolean passwordAlreadyVerified) {
        Objects.requireNonNull(identity, "identity");
        try {
            AccountSession session = requireAuthenticatedAccount();
            requireGooglePersistence();
            if (!passwordAlreadyVerified) {
                verifyBeforeGoogleLinkOrUnlink(session, confirmPassword, false);
            }

            Optional<ExternalIdentity> existingSubject = externalIdentityDao.findByProviderAndSubject(
                    ExternalIdentity.PROVIDER_GOOGLE, identity.subject());
            if (existingSubject.isPresent()) {
                ExternalIdentity ext = existingSubject.get();
                if (ext.ownerRole() == session.role() && ext.ownerId() == session.id()) {
                    throw new DuplicateOrConflictException("This Google account is already linked to your profile.");
                }
                throw new DuplicateOrConflictException("This Google account is already linked to a different TIBEB account.");
            }

            // Ensure another TIBEB account does not hold this email exclusively if we sync/store email
            Long adminExclude = session.isAdmin() ? session.id() : null;
            Long userExclude = session.isAdmin() ? null : session.id();
            Optional<Administrator> otherAdmin = administratorDao.findByEmail(identity.email());
            if (otherAdmin.isPresent() && !Objects.equals(otherAdmin.get().getId(), adminExclude)) {
                throw new DuplicateOrConflictException("The Google email address belongs to another TIBEB administrator account.");
            }
            Optional<UserAccount> otherUser = userAccountDao.findByEmail(identity.email());
            if (otherUser.isPresent() && !Objects.equals(otherUser.get().getId(), userExclude)) {
                throw new DuplicateOrConflictException("The Google email address belongs to another TIBEB user account.");
            }

            ExternalIdentity newLink = new ExternalIdentity(
                    null,
                    ExternalIdentity.PROVIDER_GOOGLE,
                    identity.subject(),
                    identity.email(),
                    true,
                    session.isAdmin() ? session.id() : null,
                    session.isAdmin() ? null : session.id(),
                    null,
                    null);
            externalIdentityDao.insert(newLink);

            // If legacy admin had no email set, populate from verified Google identity
            if (session.isAdmin()) {
                Administrator live = administratorDao.findById(session.id()).orElseThrow();
                if (live.getEmail() == null || live.getEmail().isBlank()) {
                    administratorDao.updateEmail(live.getId(), identity.email(), true);
                }
            }
            refreshCurrentSessionIfMatches(session.role(), session.id());
            return currentSession;
        } finally {
            ValidationSupport.clearChars(confirmPassword);
        }
    }

    public AccountSession unlinkGoogleFromCurrentAccount() {
        return unlinkGoogleFromCurrentAccount(null);
    }

    public AccountSession unlinkGoogleFromCurrentAccount(char[] confirmPassword) {
        try {
            AccountSession session = requireAuthenticatedAccount();
            requireGooglePersistence();
            verifyBeforeGoogleLinkOrUnlink(session, confirmPassword, true);
            if (session.isAdmin()) {
                externalIdentityDao.deleteByAdminId(ExternalIdentity.PROVIDER_GOOGLE, session.id());
            } else {
                externalIdentityDao.deleteByUserId(ExternalIdentity.PROVIDER_GOOGLE, session.id());
            }
            refreshCurrentSessionIfMatches(session.role(), session.id());
            return currentSession;
        } finally {
            ValidationSupport.clearChars(confirmPassword);
        }
    }

    private void verifyBeforeGoogleLinkOrUnlink(AccountSession session, char[] confirmPassword, boolean forUnlink) {
        boolean hasPasswordProof = confirmPassword != null && confirmPassword.length > 0;
        if (session.isAdmin()) {
            Administrator admin = administratorDao.findById(session.id())
                    .orElseThrow(() -> new AuthorizationException("Administrator account no longer exists."));
            boolean linked = externalIdentityDao != null
                    && externalIdentityDao.findByAdminId(ExternalIdentity.PROVIDER_GOOGLE, admin.getId()).isPresent();
            if (!forUnlink && linked) {
                throw new DuplicateOrConflictException("A Google account is already linked to this profile.");
            }
            if (forUnlink && !linked) {
                throw new ValidationException("No Google account is linked to this profile.");
            }
            if (hasPasswordProof) {
                verifyCurrentPasswordForSensitiveChange(admin.getPasswordHash(), confirmPassword);
            }
            return;
        }

        UserAccount user = userAccountDao.findById(session.id())
                .orElseThrow(() -> new AuthorizationException("User account no longer exists."));
        boolean linked = externalIdentityDao != null
                && externalIdentityDao.findByUserId(ExternalIdentity.PROVIDER_GOOGLE, user.getId()).isPresent();
        if (!forUnlink && linked) {
            throw new DuplicateOrConflictException("A Google account is already linked to this profile.");
        }
        if (forUnlink) {
            if (!linked) {
                throw new ValidationException("No Google account is linked to this profile.");
            }
            if (!user.hasLocalPassword()) {
                throw new ValidationException(
                        "Set a local password before disconnecting Google Sign-In so you retain access to your account.");
            }
        }
        if (hasPasswordProof && user.hasLocalPassword()) {
            verifyCurrentPasswordForSensitiveChange(user.getPasswordHash(), confirmPassword);
        }
    }

    // ------------------------------------------------------------------
    // Administrator Account & Normal User Governance (ADMIN ONLY)
    // ------------------------------------------------------------------

    public List<AdminSummary> listAdministrators() {
        requireAuthenticatedAdmin();
        return administratorDao.findAll().stream()
                .map(a -> AdminSummary.from(a, isAdminGoogleLinked(a.getId())))
                .toList();
    }

    public List<UserSummary> listUsers() {
        requireAuthenticatedAdmin();
        requireUserPersistence();
        return userAccountDao.findAll().stream()
                .map(u -> UserSummary.from(u, isUserGoogleLinked(u.getId())))
                .toList();
    }

    public AdminSummary createAdministrator(String username, String fullName, char[] password) {
        try {
            requireAuthenticatedAdmin();
            String trimmedUsername = ValidationSupport.requireNonBlank(username, "Username");
            String normalizedEmail = trimmedUsername.contains("@")
                    ? ValidationSupport.normalizeAndValidateEmail(trimmedUsername)
                    : null;
            Administrator admin = buildAdministratorEntity(trimmedUsername, normalizedEmail, fullName, password);
            if (normalizedEmail != null) {
                ensureEmailUnused(normalizedEmail, null, null);
            }
            return AdminSummary.from(administratorDao.insert(admin), false);
        } finally {
            ValidationSupport.clearChars(password);
        }
    }

    public AdminSummary createAdministratorWithEmail(String fullName, String email, char[] password) {
        try {
            requireAuthenticatedAdmin();
            String validEmail = ValidationSupport.normalizeAndValidateEmail(email);
            Administrator admin = buildAdministratorEntity(validEmail, validEmail, fullName, password);
            ensureEmailUnused(validEmail, null, null);
            return AdminSummary.from(administratorDao.insert(admin), false);
        } finally {
            ValidationSupport.clearChars(password);
        }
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
        refreshCurrentSessionIfMatches(AccountRole.ADMIN, validId);
        return AdminSummary.from(updated, isAdminGoogleLinked(validId));
    }

    public AdminSummary updateAdminDetails(long adminId, String fullName, String email) {
        requireAuthenticatedAdmin();
        long validId = ValidationSupport.requirePositiveId(adminId, "Administrator ID");
        String trimmedName = ValidationSupport.requireNonBlank(fullName, "Full name");
        Administrator current = administratorDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Administrator not found with id=" + validId));
        String trimmedEmail = email == null ? "" : email.trim();
        if (!trimmedEmail.isEmpty()) {
            String validEmail = ValidationSupport.normalizeAndValidateEmail(trimmedEmail);
            if (current.getEmail() == null || !validEmail.equalsIgnoreCase(current.getEmail())) {
                ensureEmailUnused(validEmail, validId, null);
                administratorDao.updateEmail(validId, validEmail, false);
            }
        }
        administratorDao.updateProfile(validId, trimmedName);
        Administrator updated = administratorDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Administrator not found with id=" + validId));
        refreshCurrentSessionIfMatches(AccountRole.ADMIN, validId);
        return AdminSummary.from(updated, isAdminGoogleLinked(validId));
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
        synchronized (sessionLock) {
            if (this.currentSession != null && this.currentSession.isAdmin() && this.currentSession.id() == validId) {
                if (active) {
                    this.currentSession = buildAdminSession(updated);
                } else {
                    this.currentSession = null;
                }
            }
        }
        return AdminSummary.from(updated, isAdminGoogleLinked(validId));
    }

    public UserSummary setUserActive(long userId, boolean active) {
        requireAuthenticatedAdmin();
        requireUserPersistence();
        long validId = ValidationSupport.requirePositiveId(userId, "User ID");
        userAccountDao.findById(validId)
                .orElseThrow(() -> new ValidationException("User account not found with id=" + validId));
        userAccountDao.updateActive(validId, active);
        UserAccount updated = userAccountDao.findById(validId)
                .orElseThrow(() -> new ValidationException("User account not found with id=" + validId));
        return UserSummary.from(updated, isUserGoogleLinked(validId));
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static Administrator buildAdministratorEntity(String username, String email, String fullName, char[] password) {
        String trimmedUsername = ValidationSupport.requireNonBlank(username, "Username");
        String trimmedFullName = ValidationSupport.requireNonBlank(fullName, "Full name");
        PasswordPolicy.validate(password, trimmedUsername);
        if (email != null && !email.equalsIgnoreCase(trimmedUsername)) {
            PasswordPolicy.validate(password, email);
        }
        String passwordHash = PasswordHasher.hash(password);

        Administrator admin = new Administrator();
        admin.setUsername(trimmedUsername);
        admin.setEmail(email);
        admin.setEmailVerified(false);
        admin.setFullName(trimmedFullName);
        admin.setPasswordHash(passwordHash);
        admin.setActive(true);
        admin.setFailedLoginAttempts(0);
        admin.setLockedUntil(null);
        return admin;
    }

    private void ensureEmailUnused(String normalizedEmail, Long excludeAdminId, Long excludeUserId) {
        Optional<Administrator> existingAdmin = administratorDao.findByEmail(normalizedEmail);
        if (existingAdmin.isPresent() && !Objects.equals(existingAdmin.get().getId(), excludeAdminId)) {
            throw new DuplicateOrConflictException("An account with that email address already exists.");
        }
        if (userAccountDao != null) {
            Optional<UserAccount> existingUser = userAccountDao.findByEmail(normalizedEmail);
            if (existingUser.isPresent() && !Objects.equals(existingUser.get().getId(), excludeUserId)) {
                throw new DuplicateOrConflictException("An account with that email address already exists.");
            }
        }
    }

    private static void verifyCurrentPasswordForSensitiveChange(String existingHash, char[] supplied) {
        if (supplied == null || supplied.length == 0) {
            throw new ValidationException("Current password is required to confirm this change.");
        }
        if (!PasswordHasher.verify(supplied, existingHash)) {
            throw new AuthorizationException("Current password is incorrect.");
        }
    }

    private void refreshCurrentSessionIfMatches(AccountRole role, long id) {
        synchronized (sessionLock) {
            if (this.currentSession == null || this.currentSession.role() != role || this.currentSession.id() != id) {
                return;
            }
            if (role == AccountRole.ADMIN) {
                administratorDao.findById(id).ifPresent(a -> this.currentSession = buildAdminSession(a));
            } else if (userAccountDao != null) {
                userAccountDao.findById(id).ifPresent(u -> this.currentSession = buildUserSession(u));
            }
        }
    }

    private AccountSession buildAdminSession(Administrator admin) {
        Optional<ExternalIdentity> google = externalIdentityDao != null
                ? externalIdentityDao.findByAdminId(ExternalIdentity.PROVIDER_GOOGLE, admin.getId())
                : Optional.empty();
        return new AccountSession(
                admin.getId(),
                AccountRole.ADMIN,
                admin.getEmail() != null ? admin.getEmail() : "",
                admin.getUsername(),
                admin.getFullName(),
                admin.isEmailVerified(),
                true,
                google.isPresent(),
                google.map(ExternalIdentity::email).orElse(""),
                admin.isActive(),
                admin.getCreatedAt(),
                admin.getUpdatedAt()
        );
    }

    private AccountSession buildUserSession(UserAccount user) {
        Optional<ExternalIdentity> google = externalIdentityDao != null
                ? externalIdentityDao.findByUserId(ExternalIdentity.PROVIDER_GOOGLE, user.getId())
                : Optional.empty();
        return new AccountSession(
                user.getId(),
                AccountRole.USER,
                user.getEmail(),
                "",
                user.getFullName(),
                user.isEmailVerified(),
                user.hasLocalPassword(),
                google.isPresent(),
                google.map(ExternalIdentity::email).orElse(""),
                user.isActive(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }

    private boolean isAdminGoogleLinked(Long adminId) {
        return externalIdentityDao != null && adminId != null
                && externalIdentityDao.findByAdminId(ExternalIdentity.PROVIDER_GOOGLE, adminId).isPresent();
    }

    private boolean isUserGoogleLinked(Long userId) {
        return externalIdentityDao != null && userId != null
                && externalIdentityDao.findByUserId(ExternalIdentity.PROVIDER_GOOGLE, userId).isPresent();
    }

    private void requireUserPersistence() {
        if (userAccountDao == null) {
            throw new IllegalStateException("UserAccountDao is required for ordinary user operations.");
        }
    }

    private void requireGooglePersistence() {
        requireUserPersistence();
        if (externalIdentityDao == null) {
            throw new IllegalStateException("ExternalIdentityDao is required for Google identity operations.");
        }
    }
}
