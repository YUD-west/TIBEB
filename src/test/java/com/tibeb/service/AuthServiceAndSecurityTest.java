package com.tibeb.service;

import com.tibeb.domain.Administrator;
import com.tibeb.domain.AuthorizationException;
import com.tibeb.domain.DuplicateOrConflictException;
import com.tibeb.domain.ValidationException;
import com.tibeb.persistence.AdministratorDao;
import com.tibeb.persistence.DatabaseManager;
import com.tibeb.persistence.SchemaMigrator;
import com.tibeb.persistence.SqliteAdministratorDao;
import com.tibeb.persistence.TransactionManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class AuthServiceAndSecurityTest {

    private static final Logger LOG = LoggerFactory.getLogger(AuthServiceAndSecurityTest.class);

    @TempDir
    Path tempDir;

    private static final class MutableClock extends Clock {
        private final AtomicReference<Instant> now;

        private MutableClock(Instant initial) {
            this.now = new AtomicReference<>(initial);
        }

        void advanceSeconds(long seconds) {
            now.updateAndGet(cur -> cur.plusSeconds(seconds));
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now.get();
        }
    }

    private record Env(DatabaseManager db, TransactionManager tx, AdministratorDao adminDao, MutableClock clock,
                       AuthService authService) implements AutoCloseable {
        @Override
        public void close() {
            db.close();
        }
    }

    private Env openFreshEnv(String dbName) {
        Path appDir = tempDir.resolve(dbName);
        DatabaseManager db = new DatabaseManager(appDir);
        db.initialize();
        TransactionManager tx = new TransactionManager(db);
        AdministratorDao adminDao = new SqliteAdministratorDao(tx);
        MutableClock clock = new MutableClock(Instant.parse("2026-12-04T10:00:00Z"));
        AuthService auth = new AuthService(adminDao, clock);
        return new Env(db, tx, adminDao, clock, auth);
    }

    @Test
    void firstAdminCreationIsAtomicUnderConcurrencyAndRollsBackOnFailure() throws Exception {
        try (Env env = openFreshEnv("concurrent-first-admin")) {
            assertFalse(env.authService().hasAnyAdministrator());

            // Pre-insert validation failure rolls back cleanly without inserting any row
            assertThrows(ValidationException.class,
                    () -> env.authService().createFirstAdministrator("ab", "Short User", "ethiopia_weave_2026".toCharArray()));
            assertEquals(0L, env.adminDao().countAll());

            int threads = 8;
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            CountDownLatch ready = new CountDownLatch(threads);
            CountDownLatch go = new CountDownLatch(1);
            List<Future<Throwable>> futures = new ArrayList<>();

            for (int i = 0; i < threads; i++) {
                final int idx = i;
                Callable<Throwable> task = () -> {
                    ready.countDown();
                    if (!go.await(10, TimeUnit.SECONDS)) {
                        throw new AssertionError("Timed out waiting for barrier");
                    }
                    try {
                        env.authService().createFirstAdministrator(
                                "founder" + idx,
                                "Founder Admin " + idx,
                                ("tibeb_craft_passphrase_" + idx).toCharArray());
                        return null;
                    } catch (Throwable t) {
                        return t;
                    }
                };
                futures.add(pool.submit(task));
            }

            assertTrue(ready.await(10, TimeUnit.SECONDS));
            go.countDown();

            int successes = 0;
            int conflicts = 0;
            for (Future<Throwable> f : futures) {
                Throwable err = f.get(15, TimeUnit.SECONDS);
                if (err == null) {
                    successes++;
                } else if (err instanceof DuplicateOrConflictException) {
                    conflicts++;
                } else {
                    fail("Unexpected exception during concurrent first-admin race", err);
                }
            }
            pool.shutdown();
            assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));

            assertEquals(1, successes, "Exactly one concurrent caller must win first-admin creation");
            assertEquals(threads - 1, conflicts, "All other callers must fail with DuplicateOrConflictException");
            assertEquals(1L, env.adminDao().countAll());
            assertTrue(env.authService().hasAnyAdministrator());

            // Subsequent sequential call on initialized DB also fails
            assertThrows(DuplicateOrConflictException.class,
                    () -> env.authService().createFirstAdministrator(
                            "seconduser", "Second Admin", "another_valid_passphrase".toCharArray()));
            assertEquals(1L, env.adminDao().countAll());

            // Genuine database-level multi-step write transaction rollback test:
            // Insert a row on conn, then trigger a real SQLite UNIQUE failure on the same conn;
            // verify the earlier write does NOT persist after rollback.
            assertThrows(DuplicateOrConflictException.class, () -> env.tx().inWriteTransactionVoid(conn -> {
                try (var insertCat = conn.prepareStatement(
                        "INSERT INTO craft_categories (name, description, is_system, status, created_at, updated_at) "
                                + "VALUES ('Rollback Probe', 'tmp', 0, 'ACTIVE', '2026-12-04T10:00:00Z', '2026-12-04T10:00:00Z')")) {
                    insertCat.executeUpdate();
                }
                // Second insert intentionally violates UNIQUE constraint on administrators.username
                try (var dupAdmin = conn.prepareStatement(
                        "INSERT INTO administrators (username, password_hash, full_name, active, failed_login_attempts, created_at, updated_at) "
                                + "SELECT username, password_hash, full_name, active, failed_login_attempts, created_at, updated_at FROM administrators LIMIT 1")) {
                    dupAdmin.executeUpdate();
                }
            }));
            long probeCount = env.tx().inReadOnly(conn -> {
                try (var ps = conn.prepareStatement("SELECT COUNT(*) FROM craft_categories WHERE name = 'Rollback Probe'");
                     var rs = ps.executeQuery()) {
                    return rs.next() ? rs.getLong(1) : -1L;
                }
            });
            assertEquals(0L, probeCount, "Earlier write inside failed TransactionManager transaction must roll back");
        }
    }

    @Test
    void passwordPolicyEnforcesEightCharMinimumAndRejectsCommonOrWeakPasswords() {
        // Short (< 8 trimmed), blank/whitespace-only rejected
        assertThrows(ValidationException.class, () -> PasswordPolicy.validate("1234567".toCharArray(), "admin_one"));
        assertThrows(ValidationException.class, () -> PasswordPolicy.validate("tibebb".toCharArray(), "admin_one"));
        assertThrows(ValidationException.class, () -> PasswordPolicy.validate("Ab1@xy".toCharArray(), "admin_one"));
        assertThrows(ValidationException.class, () -> PasswordPolicy.validate("  abcde ".toCharArray(), "admin_one"));
        assertThrows(ValidationException.class, () -> PasswordPolicy.validate("        ".toCharArray(), "admin_one"));
        assertThrows(ValidationException.class, () -> PasswordPolicy.validate("\t \n \t        ".toCharArray(), "admin_one"));

        // Case-insensitive username or email reuse rejected
        assertThrows(ValidationException.class, () -> PasswordPolicy.validate("admin_one".toCharArray(), "Admin_One"));
        assertThrows(ValidationException.class, () -> PasswordPolicy.validate("selam@tibeb.org".toCharArray(), "Selam@Tibeb.ORG"));

        // Repeated character, monotonic sequences, and common passwords rejected
        assertThrows(ValidationException.class, () -> PasswordPolicy.validate("aaaaaaaa".toCharArray(), "selam"));
        assertThrows(ValidationException.class, () -> PasswordPolicy.validate("11111111".toCharArray(), "selam"));
        assertThrows(ValidationException.class, () -> PasswordPolicy.validate("12345678".toCharArray(), "selam"));
        assertThrows(ValidationException.class, () -> PasswordPolicy.validate("87654321".toCharArray(), "selam"));
        assertThrows(ValidationException.class, () -> PasswordPolicy.validate("abcdefgh".toCharArray(), "selam"));
        assertThrows(ValidationException.class, () -> PasswordPolicy.validate("password".toCharArray(), "selam"));
        assertThrows(ValidationException.class, () -> PasswordPolicy.validate("Password123".toCharArray(), "selam"));
        assertThrows(ValidationException.class, () -> PasswordPolicy.validate("qwerty123".toCharArray(), "selam"));
        assertThrows(ValidationException.class, () -> PasswordPolicy.validate("admin123".toCharArray(), "other"));
        assertThrows(ValidationException.class, () -> PasswordPolicy.validate("tibeb2026".toCharArray(), "selam"));

        // Accepted: 8+ non-predictable passphrases, mixed strings, numbers, > 128 chars
        assertDoesNotThrow(() -> PasswordPolicy.validate("tibeb_craft".toCharArray(), "admin"));
        assertDoesNotThrow(() -> PasswordPolicy.validate("gondar_26".toCharArray(), "admin"));
        assertDoesNotThrow(() -> PasswordPolicy.validate("Ab1@xy99".toCharArray(), "admin"));
        assertDoesNotThrow(() -> PasswordPolicy.validate("84920175".toCharArray(), "admin"));
        char[] over128 = ("tibeb_weaver_heritage_".repeat(7)).toCharArray();
        assertTrue(over128.length > 128);
        assertDoesNotThrow(() -> PasswordPolicy.validate(over128, "selam"));
        assertDoesNotThrow(() -> PasswordPolicy.validate("Selamawit Craft Loom".toCharArray(), "adminuser"));
    }

    @Test
    void passwordHasherSupportsPerRowIterationsConstantTimeAndJdk24Benchmark() {
        char[] raw = "gondar_silk_heritage_2026".toCharArray();
        String h210 = PasswordHasher.hash(raw, 210_000);
        String h310 = PasswordHasher.hash(raw, 310_000);
        String h600 = PasswordHasher.hash(raw, 600_000);
        String hDefault = PasswordHasher.hash(raw);

        assertEquals(310_000, PasswordHasher.DEFAULT_ITERATIONS);
        assertTrue(h210.startsWith("pbkdf2_sha256$210000$"));
        assertTrue(h310.startsWith("pbkdf2_sha256$310000$"));
        assertTrue(h600.startsWith("pbkdf2_sha256$600000$"));
        assertTrue(hDefault.startsWith("pbkdf2_sha256$310000$"));
        assertNotEquals(PasswordHasher.hash(raw), hDefault, "Unique random salts required");

        assertTrue(PasswordHasher.verify(raw, h210));
        assertTrue(PasswordHasher.verify(raw, h310));
        assertTrue(PasswordHasher.verify(raw, h600));
        assertTrue(PasswordHasher.verify(raw, hDefault));
        assertFalse(PasswordHasher.verify("wrong_passphrase_2026".toCharArray(), h210));
        assertFalse(PasswordHasher.verify("wrong_passphrase_2026".toCharArray(), h600));
        assertFalse(PasswordHasher.verify("wrong_passphrase_2026".toCharArray(), hDefault));
        assertFalse(PasswordHasher.verify(raw, "malformed$hash"));
        assertFalse(PasswordHasher.verify(raw, hDefault + "$")); // trailing delimiter rejected
        assertFalse(PasswordHasher.verify(raw, "pbkdf2_sha256$abc$salt$hash"));
        assertFalse(PasswordHasher.verify(raw, "pbkdf2_sha256$0$AAAAAAAAAAAAAAAAAAAAAA==$AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="));

        // Benchmark all 3 candidates: >= 5 warm-ups + >= 10 timed runs each, reporting median & spread
        byte[] salt = new byte[16];
        for (int candidate : PasswordHasher.BENCHMARK_CANDIDATES) {
            for (int w = 0; w < 5; w++) {
                byte[] warm = PasswordHasher.derive(raw, salt, candidate);
                assertEquals(32, warm.length);
            }
            List<Double> samplesMs = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                long start = System.nanoTime();
                byte[] out = PasswordHasher.derive(raw, salt, candidate);
                long elapsed = System.nanoTime() - start;
                assertEquals(32, out.length);
                samplesMs.add(elapsed / 1_000_000.0);
            }
            Collections.sort(samplesMs);
            double min = samplesMs.getFirst();
            double max = samplesMs.getLast();
            double median = (samplesMs.get(4) + samplesMs.get(5)) / 2.0;
            double q1 = samplesMs.get(2);
            double q3 = samplesMs.get(7);
            double iqr = q3 - q1;
            double spread = max - min;
            String reportLine = String.format(
                    "PBKDF2 benchmark JDK %s candidate=%d iterations: median=%.2f ms, q1=%.2f ms, q3=%.2f ms, iqr=%.2f ms, min=%.2f ms, max=%.2f ms, spread=%.2f ms",
                    System.getProperty("java.version"), candidate, median, q1, q3, iqr, min, max, spread);
            LOG.info(reportLine);
            System.out.println(reportLine);
            assertTrue(median > 0.0);
        }
    }

    @Test
    void loginLockoutLogoutDeactivationChangePasswordAndCharZeroingWorkEndToEnd() {
        try (Env env = openFreshEnv("auth-lifecycle")) {
            char[] initialPass = "tigray_weaving_master_12".toCharArray();
            AdminSummary created = env.authService().createFirstAdministrator(
                    "AdminOne", "Selam Tesfaye", initialPass);
            assertArrayEquals(new char[initialPass.length], initialPass, "Password array must be wiped");
            assertTrue(env.adminDao().findById(created.id()).orElseThrow().getPasswordHash().startsWith("pbkdf2_sha256$310000$"));

            // Visitor mode blocked on ALL AuthService admin methods
            assertThrows(AuthorizationException.class, () -> env.authService().requireAuthenticatedAdmin());
            assertThrows(AuthorizationException.class, () -> env.authService().listAdministrators());
            char[] vCreatePass = "harar_basketry_2026".toCharArray();
            assertThrows(AuthorizationException.class, () -> env.authService().createAdministrator("vuser", "Visitor Fail", vCreatePass));
            assertArrayEquals(new char[vCreatePass.length], vCreatePass);
            assertThrows(AuthorizationException.class, () -> env.authService().updateAdminProfile(created.id(), "New Name"));
            assertThrows(AuthorizationException.class, () -> env.authService().setAdminActive(created.id(), false));
            char[] vOld = "tigray_weaving_master_12".toCharArray();
            char[] vNew = "axum_silver_heritage_2026".toCharArray();
            assertThrows(AuthorizationException.class, () -> env.authService().changePassword(vOld, vNew));
            assertArrayEquals(new char[vOld.length], vOld);
            assertArrayEquals(new char[vNew.length], vNew);

            // Unknown username & empty password login rejections
            assertThrows(AuthorizationException.class,
                    () -> env.authService().login("doesnotexist", "tigray_weaving_master_12".toCharArray()));
            assertThrows(ValidationException.class,
                    () -> env.authService().login("AdminOne", new char[0]));

            // 4 failures -> counter reaches 4, no lockout yet
            for (int i = 1; i <= 4; i++) {
                char[] wrong = ("wrong_password_" + i).toCharArray();
                assertThrows(AuthorizationException.class, () -> env.authService().login("adminone", wrong));
                assertArrayEquals(new char[wrong.length], wrong);
            }
            assertEquals(4, env.adminDao().findById(created.id()).orElseThrow().getFailedLoginAttempts());
            assertNull(env.adminDao().findById(created.id()).orElseThrow().getLockedUntil());

            // 5th failure locks out for 15 minutes (persisted across a fresh AuthService instance)
            assertThrows(AuthorizationException.class,
                    () -> env.authService().login("AdminOne", "fifth_wrong_password".toCharArray()));
            Administrator lockedRow = env.adminDao().findById(created.id()).orElseThrow();
            assertEquals(5, lockedRow.getFailedLoginAttempts());
            assertNotNull(lockedRow.getLockedUntil());

            // During cooldown (< 15 min), even VALID password is rejected with counter unchanged
            env.clock().advanceSeconds(14 * 60 + 50);
            AuthService freshServiceInstance = new AuthService(env.adminDao(), env.clock());
            char[] validDuringLock = "tigray_weaving_master_12".toCharArray();
            AuthorizationException lockEx = assertThrows(AuthorizationException.class,
                    () -> freshServiceInstance.login("AdminOne", validDuringLock));
            assertTrue(lockEx.getMessage().contains("locked"));
            assertArrayEquals(new char[validDuringLock.length], validDuringLock);
            assertEquals(5, env.adminDao().findById(created.id()).orElseThrow().getFailedLoginAttempts());

            // After cooldown expires: wrong password resets baseline to 1 and clears lockedUntil
            env.clock().advanceSeconds(20);
            assertThrows(AuthorizationException.class,
                    () -> freshServiceInstance.login("AdminOne", "still_wrong_after_lock".toCharArray()));
            Administrator resetToOne = env.adminDao().findById(created.id()).orElseThrow();
            assertEquals(1, resetToOne.getFailedLoginAttempts());
            assertNull(resetToOne.getLockedUntil());

            // Valid password signs in, resets counter to 0, exposes sanitized AdminSummary
            AdminSummary loggedIn = freshServiceInstance.login("AdminOne", "tigray_weaving_master_12".toCharArray());
            assertEquals(0, loggedIn.failedLoginAttempts());
            assertTrue(freshServiceInstance.getCurrentAdmin().isPresent());
            assertEquals(1, freshServiceInstance.listAdministrators().size());

            // Positive ID guard
            assertThrows(ValidationException.class, () -> freshServiceInstance.updateAdminProfile(0L, "New Name"));
            assertThrows(ValidationException.class, () -> freshServiceInstance.setAdminActive(-1L, false));

            // Last-active-admin protection
            assertThrows(DuplicateOrConflictException.class,
                    () -> freshServiceInstance.setAdminActive(loggedIn.id(), false));

            // Update profile happy path refreshes session; changePassword rejects weak new password + wipes buffers
            AdminSummary updatedProfile = freshServiceInstance.updateAdminProfile(loggedIn.id(), "Selamawit Tesfaye");
            assertEquals("Selamawit Tesfaye", updatedProfile.fullName());
            assertEquals("Selamawit Tesfaye", freshServiceInstance.getCurrentAdmin().orElseThrow().fullName());

            char[] okCur = "tigray_weaving_master_12".toCharArray();
            char[] weakNew = "short".toCharArray();
            assertThrows(ValidationException.class, () -> freshServiceInstance.changePassword(okCur, weakNew));
            assertArrayEquals(new char[okCur.length], okCur);
            assertArrayEquals(new char[weakNew.length], weakNew);

            // Change password validates current pass, enforces policy, zeroes buffers, invalidates old pass
            char[] badCur = "incorrect_current_pw".toCharArray();
            char[] candidateNew = "axum_silver_heritage_2026".toCharArray();
            assertThrows(AuthorizationException.class, () -> freshServiceInstance.changePassword(badCur, candidateNew));
            assertArrayEquals(new char[badCur.length], badCur);
            assertArrayEquals(new char[candidateNew.length], candidateNew);

            char[] oldGood = "tigray_weaving_master_12".toCharArray();
            char[] newGood = "axum_silver_heritage_2026".toCharArray();
            freshServiceInstance.changePassword(oldGood, newGood);
            assertArrayEquals(new char[oldGood.length], oldGood);
            assertArrayEquals(new char[newGood.length], newGood);
            assertTrue(env.adminDao().findById(created.id()).orElseThrow().getPasswordHash().startsWith("pbkdf2_sha256$310000$"));

            // Logout returns to Visitor Mode; old password fails; new password signs back in
            freshServiceInstance.logout();
            assertTrue(freshServiceInstance.getCurrentAdmin().isEmpty());
            assertThrows(AuthorizationException.class, () -> freshServiceInstance.listAdministrators());
            assertThrows(AuthorizationException.class,
                    () -> freshServiceInstance.login("AdminOne", "tigray_weaving_master_12".toCharArray()));
            freshServiceInstance.login("AdminOne", "axum_silver_heritage_2026".toCharArray());

            // Create second admin + reject duplicate username; deactivate/reactivate happy paths;
            // self-deactivation while >1 active admin clears session; inactive login rejected
            AdminSummary second = freshServiceInstance.createAdministrator(
                    "AdminTwo", "Dawit Bekele", "harar_basketry_2026".toCharArray());
            assertNotNull(second.id());
            assertTrue(env.adminDao().findById(second.id()).orElseThrow().getPasswordHash().startsWith("pbkdf2_sha256$310000$"));
            // Per-row persisted login compatibility across 210k, 600k, and default 310k hashes
            env.adminDao().updatePasswordHash(second.id(), PasswordHasher.hash("harar_basketry_2026".toCharArray(), 210_000));
            AuthService compatSession = new AuthService(env.adminDao(), env.clock());
            assertEquals(second.id(), compatSession.login("AdminTwo", "harar_basketry_2026".toCharArray()).id());
            compatSession.logout();
            env.adminDao().updatePasswordHash(second.id(), PasswordHasher.hash("harar_basketry_2026".toCharArray(), 600_000));
            assertEquals(second.id(), compatSession.login("AdminTwo", "harar_basketry_2026".toCharArray()).id());
            compatSession.logout();
            env.adminDao().updatePasswordHash(second.id(), PasswordHasher.hash("harar_basketry_2026".toCharArray()));
            assertEquals(second.id(), compatSession.login("AdminTwo", "harar_basketry_2026".toCharArray()).id());
            compatSession.logout();
            char[] dupPass = "valid_passphrase_1234".toCharArray();
            assertThrows(DuplicateOrConflictException.class,
                    () -> freshServiceInstance.createAdministrator("admintwo", "Dup", dupPass));
            assertArrayEquals(new char[dupPass.length], dupPass);

            AdminSummary deactivatedSecond = freshServiceInstance.setAdminActive(second.id(), false);
            assertFalse(deactivatedSecond.active());
            assertThrows(AuthorizationException.class,
                    () -> new AuthService(env.adminDao(), env.clock()).login("AdminTwo", "harar_basketry_2026".toCharArray()));
            AdminSummary reactivatedSecond = freshServiceInstance.setAdminActive(second.id(), true);
            assertTrue(reactivatedSecond.active());

            // Self-deactivation clears session immediately; next requireAuthenticatedAdmin throws
            freshServiceInstance.setAdminActive(loggedIn.id(), false);
            assertTrue(freshServiceInstance.getCurrentAdmin().isEmpty());
            assertThrows(AuthorizationException.class, freshServiceInstance::requireAuthenticatedAdmin);

            // Sign in as AdminTwo -> test positive non-existent ID & blank fullName while authenticated,
            // re-enable AdminOne, sign back in as AdminOne, then deactivate via DB directly -> mid-session invalidation
            freshServiceInstance.login("AdminTwo", "harar_basketry_2026".toCharArray());
            assertThrows(ValidationException.class, () -> freshServiceInstance.updateAdminProfile(99999L, "Nobody"));
            assertThrows(ValidationException.class, () -> freshServiceInstance.updateAdminProfile(second.id(), "   "));
            assertThrows(ValidationException.class, () -> freshServiceInstance.setAdminActive(99999L, true));
            freshServiceInstance.setAdminActive(loggedIn.id(), true);
            freshServiceInstance.logout();
            freshServiceInstance.login("AdminOne", "axum_silver_heritage_2026".toCharArray());
            env.adminDao().updateActive(loggedIn.id(), false);
            assertThrows(AuthorizationException.class, freshServiceInstance::requireAuthenticatedAdmin);
            assertTrue(freshServiceInstance.getCurrentAdmin().isEmpty());

            // Re-enable AdminOne so AdminTwo is not last active, sign in as AdminTwo, then delete AdminTwo row mid-session -> clears session
            freshServiceInstance.login("AdminTwo", "harar_basketry_2026".toCharArray());
            freshServiceInstance.setAdminActive(loggedIn.id(), true);
            env.tx().inWriteTransactionVoid(conn -> {
                try (var ps = conn.prepareStatement("DELETE FROM administrators WHERE id = ?")) {
                    ps.setLong(1, second.id());
                    ps.executeUpdate();
                }
            });
            assertThrows(AuthorizationException.class, freshServiceInstance::requireAuthenticatedAdmin);
            assertTrue(freshServiceInstance.getCurrentAdmin().isEmpty());
        }
    }
}
