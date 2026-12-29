package com.tibeb.service;

import com.tibeb.app.AppContext;
import com.tibeb.domain.AccountRole;
import com.tibeb.domain.ArchivalStatus;
import com.tibeb.domain.Artisan;
import com.tibeb.domain.AuthorizationException;
import com.tibeb.domain.DuplicateOrConflictException;
import com.tibeb.domain.ValidationException;
import com.tibeb.persistence.AdministratorDao;
import com.tibeb.persistence.DatabaseManager;
import com.tibeb.persistence.ExternalIdentityDao;
import com.tibeb.persistence.SchemaMigrator;
import com.tibeb.persistence.SqliteAdministratorDao;
import com.tibeb.persistence.SqliteExternalIdentityDao;
import com.tibeb.persistence.SqliteUserAccountDao;
import com.tibeb.persistence.TransactionManager;
import com.tibeb.persistence.UserAccountDao;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Comprehensive security & integration tests for TIBEB authentication upgrades:
 * v1 -> v2 schema migration, administrator email setup, normal user registration,
 * duplicate email blocking across tables, strict role separation, Google OIDC RS256/JWKS
 * verification, OAuth PKCE/state/cancellation/network failures, and safe account association.
 */
class AccountAndGoogleAuthTest {

    @TempDir
    Path tempDir;

    private static final String TEST_CLIENT_ID = "test-tibeb-desktop-client.apps.googleusercontent.com";

    private record FullEnv(DatabaseManager db,
                           TransactionManager tx,
                           AdministratorDao adminDao,
                           UserAccountDao userDao,
                           ExternalIdentityDao extDao,
                           KeyPair rsaKeys,
                           AuthService authService) implements AutoCloseable {
        @Override
        public void close() {
            db.close();
        }
    }

    private FullEnv openEnv(String name, GoogleAuthService googleAuth, Instant fixedNow) throws Exception {
        Path appDir = tempDir.resolve(name);
        DatabaseManager db = new DatabaseManager(appDir);
        db.initialize();
        TransactionManager tx = new TransactionManager(db);
        AdministratorDao adminDao = new SqliteAdministratorDao(tx);
        UserAccountDao userDao = new SqliteUserAccountDao(tx);
        ExternalIdentityDao extDao = new SqliteExternalIdentityDao(tx);
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair keys = kpg.generateKeyPair();
        Clock clock = Clock.fixed(fixedNow, ZoneOffset.UTC);
        AuthService auth = new AuthService(adminDao, userDao, extDao, googleAuth, clock);
        return new FullEnv(db, tx, adminDao, userDao, extDao, keys, auth);
    }

    @Test
    void schemaMigratesSafelyFromV1ToV2PreservingLegacyAdminsAndAllowingEmailLogin() throws Exception {
        Path v1Dir = tempDir.resolve("legacy-v1-upgrade");
        Files.createDirectories(v1Dir);
        Files.createDirectories(v1Dir.resolve("backups"));
        Path dbFile = v1Dir.resolve("tibeb.db");

        // Build an authentic Schema Version 1 SQLite database containing a legacy username-only admin
        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbFile);
             Statement st = conn.createStatement()) {
            String legacyHash = PasswordHasher.hash("legacyPass99".toCharArray());
            for (String ddl : List.of(
                    "CREATE TABLE artisans (id INTEGER PRIMARY KEY AUTOINCREMENT, artisan_code TEXT UNIQUE, full_name TEXT, region TEXT, town_or_community TEXT, craft_specialty TEXT, years_experience INTEGER, background_bio TEXT, contact_info TEXT, status TEXT, created_at TEXT, updated_at TEXT)",
                    "CREATE TABLE craft_categories (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT UNIQUE, description TEXT, is_system INTEGER, status TEXT, created_at TEXT, updated_at TEXT)",
                    "CREATE TABLE craft_origins (id INTEGER PRIMARY KEY AUTOINCREMENT, origin_name TEXT, region TEXT, craft_category_id INTEGER, cultural_background TEXT, traditional_techniques TEXT, status TEXT, created_at TEXT, updated_at TEXT)",
                    "CREATE TABLE products (id INTEGER PRIMARY KEY AUTOINCREMENT, product_sku TEXT UNIQUE, name TEXT, artisan_id INTEGER, origin_id INTEGER, materials TEXT, description TEXT, unit_price_santim INTEGER, status TEXT, created_at TEXT, updated_at TEXT)",
                    "CREATE TABLE artisan_stories (id INTEGER PRIMARY KEY AUTOINCREMENT, artisan_id INTEGER, product_id INTEGER, title TEXT, story_type TEXT, narrative TEXT, created_at TEXT, updated_at TEXT)",
                    "CREATE TABLE digital_identities (id INTEGER PRIMARY KEY AUTOINCREMENT, product_id INTEGER UNIQUE, passport_code TEXT UNIQUE, qr_payload TEXT, payload_checksum TEXT, status TEXT, issued_at TEXT, updated_at TEXT)",
                    "CREATE TABLE sales_records (id INTEGER PRIMARY KEY AUTOINCREMENT, sale_reference TEXT UNIQUE, product_id INTEGER, quantity INTEGER, unit_price_santim INTEGER, artisan_earning_santim INTEGER, distribution_channel TEXT, destination_info TEXT, sale_date TEXT, notes TEXT, record_status TEXT, void_reason TEXT, voided_at TEXT, voided_by_admin_id INTEGER REFERENCES administrators(id), created_at TEXT)",
                    "CREATE TABLE administrators (id INTEGER PRIMARY KEY AUTOINCREMENT, username TEXT NOT NULL UNIQUE COLLATE NOCASE, password_hash TEXT NOT NULL, full_name TEXT NOT NULL, active INTEGER NOT NULL DEFAULT 1, failed_login_attempts INTEGER NOT NULL DEFAULT 0, locked_until TEXT, created_at TEXT NOT NULL, updated_at TEXT NOT NULL)"
            )) {
                st.execute(ddl);
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO administrators (username, password_hash, full_name, active, failed_login_attempts, created_at, updated_at) VALUES (?, ?, ?, 1, 0, ?, ?)")) {
                ps.setString(1, "LegacyRoot");
                ps.setString(2, legacyHash);
                ps.setString(3, "Legacy Root Admin");
                ps.setString(4, "2026-01-01T00:00:00Z");
                ps.setString(5, "2026-01-01T00:00:00Z");
                ps.executeUpdate();
            }
            st.execute("PRAGMA user_version = 1;");
        }

        // Opening AppContext runs SchemaMigrator (WAL backup + v1 -> v2 upgrade)
        try (AppContext ctx = AppContext.open(v1Dir)) {
            try (Connection c = ctx.databaseManager().openConnection();
                 Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("PRAGMA user_version;")) {
                assertTrue(rs.next());
                assertEquals(SchemaMigrator.TARGET_VERSION, rs.getInt(1));
            }
            List<Path> preMigrationBackups;
            try (var stream = Files.list(v1Dir.resolve("backups"))) {
                preMigrationBackups = stream.filter(p -> p.getFileName().toString().startsWith("tibeb-pre-v2-")).toList();
            }
            assertEquals(1, preMigrationBackups.size(), "Pre-migration backup must be created before v1 -> v2 upgrade");

            // Legacy admin signs in seamlessly with legacy username, then sets email
            AccountSession legacySession = ctx.authService().signIn("LegacyRoot", "legacyPass99".toCharArray());
            assertTrue(legacySession.isAdmin());
            assertEquals("", legacySession.email());

            AccountSession withEmail = ctx.authService().updateOwnAccountProfile(
                    "Legacy Root Admin", "legacy.root@tibeb.org", "legacyPass99".toCharArray());
            assertEquals("legacy.root@tibeb.org", withEmail.email());

            ctx.authService().logout();
            AccountSession byEmail = ctx.authService().signIn("LEGACY.ROOT@TIBEB.ORG", "legacyPass99".toCharArray());
            assertEquals(AccountRole.ADMIN, byEmail.role());
        }
    }

    @Test
    void firstAdminEmailSetupNormalRegistrationDuplicateEmailsAndRoleSeparation() throws Exception {
        Path appDir = tempDir.resolve("roles-and-registration");
        try (AppContext ctx = AppContext.open(appDir)) {
            AuthService auth = ctx.authService();

            // Invalid email rejected
            assertThrows(ValidationException.class,
                    () -> auth.createFirstAdministratorWithEmail("Admin", "not-an-email", "secret_tibeb".toCharArray()));
            assertFalse(auth.hasAnyAdministrator());

            // Valid first admin created cleanly (second attempt rejected atomically)
            AdminSummary admin = auth.createFirstAdministratorWithEmail(
                    "Selam Admin", "Admin@Tibeb.org", "admin_tibeb_1".toCharArray());
            assertEquals("admin@tibeb.org", admin.email());
            assertTrue(auth.hasAnyAdministrator());
            assertThrows(DuplicateOrConflictException.class,
                    () -> auth.createFirstAdministratorWithEmail("Second", "other@tibeb.org", "admin_tibeb_1".toCharArray()));

            // Normal user registration rejects duplicate admin email & weak/short passwords
            assertThrows(DuplicateOrConflictException.class,
                    () -> auth.registerUser("Copycat", "ADMIN@tibeb.org", "user_tibeb_1".toCharArray()));
            assertThrows(ValidationException.class,
                    () -> auth.registerUser("Short Pass", "user@tibeb.org", "1234567".toCharArray()));
            assertThrows(ValidationException.class,
                    () -> auth.registerUser("Common Pass", "user@tibeb.org", "password123".toCharArray()));

            // Valid normal user registration creates USER (never ADMIN), hashed PBKDF2
            UserSummary registered = auth.registerUser("Dawit Bekele", "Dawit@Example.com", "dawit_craft_1".toCharArray());
            assertEquals("dawit@example.com", registered.email());
            assertTrue(registered.hasLocalPassword());
            assertThrows(DuplicateOrConflictException.class,
                    () -> auth.registerUser("Dup User", "DAWIT@example.com", "dawit_999".toCharArray()));

            // Wrong password rejected; valid email login succeeds with USER role
            assertThrows(AuthorizationException.class,
                    () -> auth.signIn("dawit@example.com", "wrong_pw_1".toCharArray()));
            AccountSession userSession = auth.signIn("dawit@example.com", "dawit_craft_1".toCharArray());
            assertEquals(AccountRole.USER, userSession.role());
            assertFalse(userSession.isAdmin());
            assertTrue(auth.getCurrentAdmin().isEmpty());

            // Normal USER is strictly rejected from all admin services & role operations
            assertThrows(AuthorizationException.class, auth::requireAuthenticatedAdmin);
            assertThrows(AuthorizationException.class, auth::listAdministrators);
            assertThrows(AuthorizationException.class, auth::listUsers);
            assertThrows(AuthorizationException.class, () -> ctx.artisanService().registerArtisan(
                    new Artisan(null, "ART-1", "Blocked", "Amhara", "Gondar", "Weaving", 5, "", "", ArchivalStatus.ACTIVE, null, null)));
            assertThrows(AuthorizationException.class,
                    () -> auth.createAdministratorWithEmail("Escalated", "esc@tibeb.org", "secret_tibeb".toCharArray()));

            // Profile update (name + email) without forced repeated password prompt
            AccountSession updatedProfile = auth.updateOwnAccountProfile("Dawit Updated", "dawit.new@example.com");
            assertEquals("Dawit Updated", updatedProfile.fullName());
            assertEquals("dawit.new@example.com", updatedProfile.email());

            // Password change for normal user & verify old rejected / new accepted
            auth.changePassword("dawit_craft_1".toCharArray(), "newdawit99".toCharArray());
            auth.logout();
            assertThrows(AuthorizationException.class, () -> auth.signIn("dawit.new@example.com", "dawit_craft_1".toCharArray()));
            assertEquals(AccountRole.USER, auth.signIn("dawit.new@example.com", "newdawit99".toCharArray()).role());

            // Admin deactivates and reactivates registered user; deactivated user cannot sign in
            auth.logout();
            auth.signIn("admin@tibeb.org", "admin_tibeb_1".toCharArray());
            UserSummary deactivated = auth.setUserActive(registered.id(), false);
            assertFalse(deactivated.active());
            auth.logout();
            assertThrows(AuthorizationException.class, () -> auth.signIn("dawit.new@example.com", "newdawit99".toCharArray()));

            auth.signIn("admin@tibeb.org", "admin_tibeb_1".toCharArray());
            assertTrue(auth.setUserActive(registered.id(), true).active());
            auth.logout();

            // Repeated failed logins lock out normal user after MAX_FAILED_ATTEMPTS
            for (int i = 0; i < AuthService.MAX_FAILED_ATTEMPTS; i++) {
                AuthorizationException fail = assertThrows(AuthorizationException.class,
                        () -> auth.signIn("dawit.new@example.com", "wrong_pass_99".toCharArray()));
                if (i == AuthService.MAX_FAILED_ATTEMPTS - 1) {
                    assertTrue(fail.getMessage().toLowerCase().contains("locked"));
                }
            }
            assertThrows(AuthorizationException.class,
                    () -> auth.signIn("dawit.new@example.com", "newdawit99".toCharArray()));

            // DB check constraint rejects altering user_accounts.role away from 'USER'
            try (Connection c = ctx.databaseManager().openConnection();
                 Statement st = c.createStatement()) {
                assertThrows(Exception.class,
                        () -> st.execute("UPDATE user_accounts SET role = 'ADMIN' WHERE email = 'dawit.new@example.com'"));
            }
        }
    }

    @Test
    void googleIdTokenVerifierValidatesRs256SignatureAndRejectsTamperedOrUnverifiedClaims() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair keys = kpg.generateKeyPair();
        KeyPair otherKeys = kpg.generateKeyPair();
        Instant now = Instant.parse("2026-12-28T12:00:00Z");
        Clock fixedClock = Clock.fixed(now, ZoneOffset.UTC);

        String jwks = buildJwksJson("kid-1", (RSAPublicKey) keys.getPublic());
        GoogleIdTokenVerifier verifier = new GoogleIdTokenVerifier(() -> jwks, fixedClock);

        String validJwt = signJwt(keys, "kid-1",
                "https://accounts.google.com", TEST_CLIENT_ID, TEST_CLIENT_ID,
                "google-sub-12345", "Meron.Tadesse@Gmail.com", true, "Meron Tadesse",
                now.plusSeconds(600).getEpochSecond(), now.getEpochSecond(), "nonce-abc");
        GoogleVerifiedIdentity ok = verifier.verify(validJwt, TEST_CLIENT_ID, "nonce-abc");
        assertEquals("google-sub-12345", ok.subject());
        assertEquals("meron.tadesse@gmail.com", ok.email());
        assertTrue(ok.emailVerified());
        assertEquals("Meron Tadesse", ok.fullName());

        // Reject unverified email
        String unverifiedJwt = signJwt(keys, "kid-1",
                "https://accounts.google.com", TEST_CLIENT_ID, TEST_CLIENT_ID,
                "google-sub-12345", "meron@gmail.com", false, "Meron",
                now.plusSeconds(600).getEpochSecond(), now.getEpochSecond(), "nonce-abc");
        assertThrows(AuthorizationException.class, () -> verifier.verify(unverifiedJwt, TEST_CLIENT_ID, "nonce-abc"));

        // Reject expired token
        String expiredJwt = signJwt(keys, "kid-1",
                "https://accounts.google.com", TEST_CLIENT_ID, TEST_CLIENT_ID,
                "google-sub-12345", "meron@gmail.com", true, "Meron",
                now.minusSeconds(120).getEpochSecond(), now.minusSeconds(600).getEpochSecond(), "nonce-abc");
        assertThrows(AuthorizationException.class, () -> verifier.verify(expiredJwt, TEST_CLIENT_ID, "nonce-abc"));

        // Reject wrong issuer, wrong audience, wrong nonce, bad RSA signature
        String wrongIss = signJwt(keys, "kid-1",
                "https://evil.example.com", TEST_CLIENT_ID, TEST_CLIENT_ID,
                "google-sub-12345", "meron@gmail.com", true, "Meron",
                now.plusSeconds(600).getEpochSecond(), now.getEpochSecond(), "nonce-abc");
        assertThrows(AuthorizationException.class, () -> verifier.verify(wrongIss, TEST_CLIENT_ID, "nonce-abc"));

        String wrongAud = signJwt(keys, "kid-1",
                "https://accounts.google.com", "wrong-client-id", "wrong-client-id",
                "google-sub-12345", "meron@gmail.com", true, "Meron",
                now.plusSeconds(600).getEpochSecond(), now.getEpochSecond(), "nonce-abc");
        assertThrows(AuthorizationException.class, () -> verifier.verify(wrongAud, TEST_CLIENT_ID, "nonce-abc"));

        assertThrows(AuthorizationException.class, () -> verifier.verify(validJwt, TEST_CLIENT_ID, "wrong-nonce"));

        String badSigJwt = signJwt(otherKeys, "kid-1",
                "https://accounts.google.com", TEST_CLIENT_ID, TEST_CLIENT_ID,
                "google-sub-12345", "meron@gmail.com", true, "Meron",
                now.plusSeconds(600).getEpochSecond(), now.getEpochSecond(), "nonce-abc");
        assertThrows(AuthorizationException.class, () -> verifier.verify(badSigJwt, TEST_CLIENT_ID, "nonce-abc"));
    }

    @Test
    void googleIdentityAssociationPreventsAutoMergeAndHandlesPkceLoopbackAndCancellation() throws Exception {
        Instant now = Instant.parse("2026-12-28T12:00:00Z");
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair keys = kpg.generateKeyPair();
        String jwks = buildJwksJson("kid-pkce", (RSAPublicKey) keys.getPublic());
        GoogleIdTokenVerifier verifier = new GoogleIdTokenVerifier(() -> jwks, Clock.fixed(now, ZoneOffset.UTC));

        // 1. Unconfigured OAuth fails cleanly without simulation
        GoogleAuthService unconfigured = new GoogleAuthService(new GoogleOAuthConfig("", "", tempDir.resolve("missing.properties")));
        assertFalse(unconfigured.isConfigured());
        assertThrows(ValidationException.class, () -> unconfigured.authenticate(new GoogleAuthService.CancelHandle()));

        // 2. State CSRF mismatch rejected cleanly
        GoogleOAuthConfig cfg = new GoogleOAuthConfig(TEST_CLIENT_ID, "", null);
        GoogleAuthService stateMismatchOauth = new GoogleAuthService(
                cfg,
                verifier,
                uri -> {
                    var q = GoogleAuthService.parseQueryString(uri.getRawQuery());
                    String cbUrl = q.get("redirect_uri") + "?code=auth-code-xyz&state=tampered-state";
                    HttpURLConnection c = (HttpURLConnection) URI.create(cbUrl).toURL().openConnection();
                    c.getResponseCode();
                    c.disconnect();
                },
                (c, code, redirectUri, codeVerifier) -> "",
                Duration.ofSeconds(10));
        AuthorizationException stateEx = assertThrows(AuthorizationException.class,
                () -> stateMismatchOauth.authenticate(new GoogleAuthService.CancelHandle()));
        assertTrue(stateEx.getMessage().toLowerCase().contains("state"));

        // 3. End-to-end loopback PKCE + S256 challenge + state + nonce + ID token verification
        AtomicReference<String> observedCodeChallenge = new AtomicReference<>();
        AtomicReference<String> capNonce = new AtomicReference<>();
        GoogleAuthService oauthWithNonce = new GoogleAuthService(
                cfg,
                verifier,
                uri -> {
                    var q = GoogleAuthService.parseQueryString(uri.getRawQuery());
                    observedCodeChallenge.set(q.get("code_challenge"));
                    assertEquals("S256", q.get("code_challenge_method"));
                    capNonce.set(q.get("nonce"));
                    String cbUrl = q.get("redirect_uri") + "?code=auth-code-xyz&state=" + q.get("state");
                    HttpURLConnection c = (HttpURLConnection) URI.create(cbUrl).toURL().openConnection();
                    assertEquals(200, c.getResponseCode());
                    c.disconnect();
                },
                (c, code, redirectUri, codeVerifier) -> {
                    assertEquals(observedCodeChallenge.get(), GoogleAuthService.sha256Base64Url(codeVerifier));
                    return signJwt(keys, "kid-pkce",
                            "https://accounts.google.com", TEST_CLIENT_ID, TEST_CLIENT_ID,
                            "sub-loopback-99", "Abebe.Google@gmail.com", true, "Abebe Tesfaye",
                            now.plusSeconds(600).getEpochSecond(), now.getEpochSecond(), capNonce.get());
                },
                Duration.ofSeconds(10));

        try (FullEnv env = openEnv("google-e2e", oauthWithNonce, now)) {
            // New Google user registers as USER (no admin role)
            AccountSession gSession = env.authService().signInWithGoogle(new GoogleAuthService.CancelHandle());
            assertEquals(AccountRole.USER, gSession.role());
            assertTrue(gSession.googleLinked());
            assertFalse(gSession.hasLocalPassword());
            assertEquals("abebe.google@gmail.com", gSession.email());
            assertThrows(AuthorizationException.class, () -> env.authService().requireAuthenticatedAdmin());

            // Cannot disconnect Google while account has no local password
            assertThrows(ValidationException.class,
                    () -> env.authService().unlinkGoogleFromCurrentAccount(new char[0]));

            // Set local password, then unlink succeeds (requires password confirmation), then sign in locally
            env.authService().setLocalPassword("abebeLocal9".toCharArray());
            env.authService().unlinkGoogleFromCurrentAccount("abebeLocal9".toCharArray());
            env.authService().logout();

            // Unauthenticated Google sign-in cannot auto-merge with unlinked local email account
            assertThrows(AuthorizationException.class,
                    () -> env.authService().signInWithGoogle(new GoogleAuthService.CancelHandle()));

            // Sign in locally, re-link Google with verified password confirmation
            env.authService().signIn("abebe.google@gmail.com", "abebeLocal9".toCharArray());
            AccountSession relinked = env.authService().linkCurrentAccountWithGoogle(
                    new GoogleAuthService.CancelHandle(), "abebeLocal9".toCharArray());
            assertTrue(relinked.googleLinked());

            // Create admin and link a separate Google sub to admin; subsequent Google login preserves ADMIN role
            env.authService().logout();
            env.authService().createFirstAdministratorWithEmail("Admin Chief", "chief@tibeb.org", "chiefPass9".toCharArray());
            env.authService().signIn("chief@tibeb.org", "chiefPass9".toCharArray());
            env.authService().associateGoogleIdentityToCurrentAccount(
                    new GoogleVerifiedIdentity("sub-admin-01", "chief.google@gmail.com", true, "Admin Chief"),
                    "chiefPass9".toCharArray());
            env.authService().logout();
            AccountSession adminViaGoogle = env.authService().authenticateWithGoogleIdentity(
                    new GoogleVerifiedIdentity("sub-admin-01", "chief.google@gmail.com", true, "Admin Chief"));
            assertEquals(AccountRole.ADMIN, adminViaGoogle.role());
        }

        // 3. OAuth browser denial & mid-flight cancellation handling
        GoogleAuthService deniedOauth = new GoogleAuthService(
                cfg, verifier,
                uri -> {
                    var q = GoogleAuthService.parseQueryString(uri.getRawQuery());
                    HttpURLConnection c = (HttpURLConnection) URI.create(
                            q.get("redirect_uri") + "?error=access_denied&state=" + q.get("state")).toURL().openConnection();
                    c.getResponseCode();
                    c.disconnect();
                },
                (c, code, red, v) -> "",
                Duration.ofSeconds(10));
        AuthorizationException deniedEx = assertThrows(AuthorizationException.class,
                () -> deniedOauth.authenticate(new GoogleAuthService.CancelHandle()));
        assertTrue(deniedEx.getMessage().toLowerCase().contains("cancelled"));

        GoogleAuthService.CancelHandle midCancel = new GoogleAuthService.CancelHandle();
        CountDownLatch started = new CountDownLatch(1);
        GoogleAuthService hangingOauth = new GoogleAuthService(
                cfg, verifier,
                uri -> started.countDown(),
                (c, code, red, v) -> "",
                Duration.ofSeconds(15));
        Thread cancelThread = new Thread(() -> {
            try {
                started.await(5, TimeUnit.SECONDS);
                Thread.sleep(60);
                midCancel.cancel();
            } catch (InterruptedException ignored) {
            }
        });
        cancelThread.start();
        assertThrows(AuthorizationException.class, () -> hangingOauth.authenticate(midCancel));

        // 4. Token-exchange network error fails cleanly with AuthorizationException
        GoogleAuthService networkFailOauth = new GoogleAuthService(
                cfg, verifier,
                uri -> {
                    var q = GoogleAuthService.parseQueryString(uri.getRawQuery());
                    HttpURLConnection c = (HttpURLConnection) URI.create(
                            q.get("redirect_uri") + "?code=auth-code-xyz&state=" + q.get("state")).toURL().openConnection();
                    c.getResponseCode();
                    c.disconnect();
                },
                (c, code, red, v) -> {
                    throw new java.io.IOException("Simulated network timeout");
                },
                Duration.ofSeconds(10));
        assertThrows(AuthorizationException.class,
                () -> networkFailOauth.authenticate(new GoogleAuthService.CancelHandle()));
    }

    private static String buildJwksJson(String kid, RSAPublicKey pub) {
        String n = b64UrlUnsigned(pub.getModulus().toByteArray());
        String e = b64UrlUnsigned(pub.getPublicExponent().toByteArray());
        return "{\"keys\":[{\"kty\":\"RSA\",\"alg\":\"RS256\",\"use\":\"sig\",\"kid\":\"" + kid
                + "\",\"n\":\"" + n + "\",\"e\":\"" + e + "\"}]}";
    }

    private static String b64UrlUnsigned(byte[] signedBigInt) {
        byte[] unsigned = signedBigInt;
        if (signedBigInt.length > 1 && signedBigInt[0] == 0) {
            unsigned = new byte[signedBigInt.length - 1];
            System.arraycopy(signedBigInt, 1, unsigned, 0, unsigned.length);
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(unsigned);
    }

    private static String signJwt(KeyPair keys,
                                  String kid,
                                  String iss,
                                  String aud,
                                  String azp,
                                  String sub,
                                  String email,
                                  boolean emailVerified,
                                  String name,
                                  long exp,
                                  long iat,
                                  String nonce) throws Exception {
        String headerJson = "{\"alg\":\"RS256\",\"typ\":\"JWT\",\"kid\":\"" + kid + "\"}";
        String payloadJson = "{\"iss\":\"" + iss + "\","
                + "\"aud\":\"" + aud + "\","
                + "\"azp\":\"" + azp + "\","
                + "\"sub\":\"" + sub + "\","
                + "\"email\":\"" + email + "\","
                + "\"email_verified\":" + emailVerified + ","
                + "\"name\":\"" + name + "\","
                + "\"nonce\":\"" + nonce + "\","
                + "\"iat\":" + iat + ","
                + "\"exp\":" + exp + "}";
        String h = Base64.getUrlEncoder().withoutPadding().encodeToString(headerJson.getBytes(StandardCharsets.UTF_8));
        String p = Base64.getUrlEncoder().withoutPadding().encodeToString(payloadJson.getBytes(StandardCharsets.UTF_8));
        String input = h + "." + p;
        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initSign(keys.getPrivate());
        sig.update(input.getBytes(StandardCharsets.US_ASCII));
        String s = Base64.getUrlEncoder().withoutPadding().encodeToString(sig.sign());
        return input + "." + s;
    }
}
