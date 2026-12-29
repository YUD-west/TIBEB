package com.tibeb.persistence;

import com.tibeb.domain.PersistenceException;
import com.tibeb.domain.ValidationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Provides WAL-safe database backups (PRAGMA wal_checkpoint(TRUNCATE) + VACUUM INTO + read-only validation)
 * and verified Windows database restore with safe atomic staging and interrupted-replacement recovery.
 */
public class BackupManager {

    private static final Logger LOG = LoggerFactory.getLogger(BackupManager.class);
    private static final List<String> REQUIRED_TABLES_V1 = List.of(
            "artisans",
            "craft_categories",
            "craft_origins",
            "products",
            "artisan_stories",
            "digital_identities",
            "sales_records",
            "administrators"
    );

    private static final List<String> REQUIRED_TABLES_V2 = List.of(
            "artisans",
            "craft_categories",
            "craft_origins",
            "products",
            "artisan_stories",
            "digital_identities",
            "sales_records",
            "administrators",
            "user_accounts",
            "external_identities"
    );

    private final DatabaseManager databaseManager;

    public BackupManager(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    /**
     * Creates and validates a self-contained SQLite backup snapshot at targetBackupFile.
     */
    public Path createBackup(Path targetBackupFile) {
        if (targetBackupFile == null) {
            throw new ValidationException("Backup target path is required.");
        }
        Path normalizedTarget = targetBackupFile.toAbsolutePath().normalize();
        try {
            if (normalizedTarget.getParent() != null) {
                Files.createDirectories(normalizedTarget.getParent());
            }
        } catch (IOException ex) {
            throw new PersistenceException("Failed to create backup directory.", ex);
        }

        Path tempBackup = normalizedTarget.resolveSibling(
                normalizedTarget.getFileName().toString() + ".bak.tmp");

        ReentrantReadWriteLock.WriteLock maintenanceLock = databaseManager.acquireMaintenanceLock();
        try {
            Files.deleteIfExists(tempBackup);
            int sourceUserVersion;
            try (Connection conn = openDirectUnpooledForBackup()) {
                sourceUserVersion = readUserVersion(conn);
                checkpointWalStrictly(conn);
                executeVacuumInto(conn, tempBackup);
            }

            validateSqliteFile(tempBackup, sourceUserVersion, sourceUserVersion);
            moveWithAtomicFallback(tempBackup, normalizedTarget);
            LOG.info("Verified WAL-safe backup created at {}", normalizedTarget);
            return normalizedTarget;
        } catch (IOException ex) {
            cleanupQuietly(tempBackup);
            throw new PersistenceException("Failed to finalize backup file " + normalizedTarget, ex);
        } catch (SQLException ex) {
            cleanupQuietly(tempBackup);
            throw new PersistenceException("Database backup failed: " + ex.getMessage(), ex);
        } catch (RuntimeException ex) {
            cleanupQuietly(tempBackup);
            throw ex;
        } finally {
            maintenanceLock.unlock();
        }
    }

    /**
     * Validates a candidate backup file read-only, acquires exclusive maintenance lock,
     * replaces the live database safely with pre-restore backup and interrupted-replacement recovery,
     * and re-verifies integrity and migrations.
     */
    public void restoreBackup(Path candidateBackupFile) {
        restoreBackup(candidateBackupFile, null);
    }

    /**
     * Package-private overload allowing tests to inject a post-swap failure to verify rollback recovery.
     */
    void restoreBackup(Path candidateBackupFile, Runnable postSwapValidationHook) {
        if (candidateBackupFile == null || !Files.isRegularFile(candidateBackupFile)) {
            throw new ValidationException("Selected backup file does not exist.");
        }
        Path normalizedCandidate = candidateBackupFile.toAbsolutePath().normalize();

        // Step 1: Pre-validate candidate backup read-only before touching live database
        validateSqliteFile(normalizedCandidate, 1, SchemaMigrator.TARGET_VERSION);

        ReentrantReadWriteLock.WriteLock maintenanceLock = databaseManager.acquireMaintenanceLock();
        Path dbPath = databaseManager.getDatabasePath();
        Path prevTmp = databaseManager.getPreviousBackupTempPath();
        Path restoreTmp = databaseManager.getRestoreStagingTempPath();

        boolean movedCurrentToPrev = false;
        try {
            // Step 2: Close internal connections and create a mandatory verified safety snapshot
            // BEFORE deleting WAL sidecars or touching dbPath. If checkpointing or snapshotting fails,
            // restoration aborts cleanly preserving the original database and any uncheckpointed WAL data.
            databaseManager.shutdownConnections();
            if (Files.exists(dbPath)) {
                String ts = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").format(LocalDateTime.now());
                Path safetySnapshot = databaseManager.getBackupsDirectory()
                        .resolve("tibeb-pre-restore-" + ts + ".db");
                createSafetySnapshotLocked(safetySnapshot);
            }

            // Step 3: Stage on same volume, remove checkpointed WAL/SHM, swap safely
            Files.copy(normalizedCandidate, restoreTmp, StandardCopyOption.REPLACE_EXISTING);
            databaseManager.deleteWalSidecarFiles();

            if (Files.exists(dbPath)) {
                moveWithAtomicFallback(dbPath, prevTmp);
                movedCurrentToPrev = true;
            }
            moveWithAtomicFallback(restoreTmp, dbPath);

            // Step 4: Reopen WAL, verify integrity, run forward migrations if needed
            databaseManager.configureWalMode();
            validateSqliteFile(dbPath, 1, SchemaMigrator.TARGET_VERSION);
            if (postSwapValidationHook != null) {
                postSwapValidationHook.run();
            }
            new SchemaMigrator(databaseManager).migrateIfNeeded();

            // Step 5: Delete prevTmp only after all post-swap checks succeed
            Files.deleteIfExists(prevTmp);
            LOG.info("Database successfully restored from {}", normalizedCandidate);
        } catch (Throwable ex) {
            if (movedCurrentToPrev && Files.exists(prevTmp)) {
                rollbackToPreviousDatabase(dbPath, prevTmp, ex);
            }
            cleanupQuietly(restoreTmp);
            if (ex instanceof ValidationException ve) {
                throw ve;
            }
            if (ex instanceof PersistenceException pe) {
                throw pe;
            }
            if (ex instanceof IOException ioe) {
                throw new PersistenceException("Failed to replace database file during restore.", ioe);
            }
            if (!movedCurrentToPrev) {
                throw new PersistenceException(
                        "Database restore aborted safely before modifying live database: " + ex.getMessage(), ex);
            }
            throw new PersistenceException("Database restore failed and was rolled back: " + ex.getMessage(), ex);
        } finally {
            cleanupQuietly(restoreTmp);
            maintenanceLock.unlock();
        }
    }

    private void rollbackToPreviousDatabase(Path dbPath, Path prevTmp, Throwable originalFailure) {
        try {
            databaseManager.shutdownConnections();
            databaseManager.deleteWalSidecarFiles();
            moveWithAtomicFallback(prevTmp, dbPath);
            databaseManager.configureWalMode();
            LOG.warn("Restored previous database {} after post-swap failure: {}",
                    dbPath, originalFailure.getMessage());
        } catch (Throwable rollbackEx) {
            originalFailure.addSuppressed(rollbackEx);
            LOG.error("CRITICAL: Failed to roll back database from {} to {}", prevTmp, dbPath, rollbackEx);
        }
    }

    private Connection openDirectUnpooledForBackup() throws SQLException {
        org.sqlite.SQLiteConfig config = new org.sqlite.SQLiteConfig();
        config.enforceForeignKeys(true);
        config.setBusyTimeout(5000);
        return java.sql.DriverManager.getConnection(
                "jdbc:sqlite:" + databaseManager.getDatabasePath(), config.toProperties());
    }

    private void createSafetySnapshotLocked(Path target) throws SQLException, IOException {
        Path temp = target.resolveSibling(target.getFileName().toString() + ".bak.tmp");
        try (Connection conn = openDirectUnpooledForBackup()) {
            int ver = readUserVersion(conn);
            if (ver < 1 || ver > SchemaMigrator.TARGET_VERSION) {
                throw new PersistenceException(
                        "Cannot snapshot live database with unsupported schema version (" + ver + ").");
            }
            checkpointWalStrictly(conn);
            executeVacuumInto(conn, temp);
            validateSqliteFile(temp, ver, ver);
            moveWithAtomicFallback(temp, target);
        } finally {
            cleanupQuietly(temp);
        }
    }

    private void checkpointWalStrictly(Connection conn) throws SQLException {
        for (int attempt = 1; attempt <= 3; attempt++) {
            try (Statement stmt = conn.createStatement();
                 ResultSet rs = stmt.executeQuery("PRAGMA wal_checkpoint(TRUNCATE);")) {
                if (rs.next()) {
                    int busy = rs.getInt(1);
                    if (busy == 0) {
                        return;
                    }
                    LOG.warn("WAL checkpoint returned busy={} on attempt {}", busy, attempt);
                }
            }
            if (attempt < 3) {
                try {
                    Thread.sleep(150L);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new PersistenceException("Interrupted while waiting for WAL checkpoint.", ie);
                }
            }
        }
        throw new PersistenceException(
                "Database is busy and WAL checkpoint could not complete cleanly. Close active operations and retry.");
    }

    private void executeVacuumInto(Connection conn, Path destination) throws SQLException {
        String escapedPath = destination.toAbsolutePath().toString().replace("'", "''");
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("VACUUM INTO '" + escapedPath + "';");
        }
    }

    /**
     * Validates a SQLite file read-only: PRAGMA integrity_check == 'ok',
     * user_version within [minVersion, maxVersion], and all 8 required tables present.
     */
    public static void validateSqliteFile(Path sqliteFile, int minVersion, int maxVersion) {
        try (Connection conn = DatabaseManager.openReadOnlyConnection(sqliteFile);
             Statement stmt = conn.createStatement()) {
            try (ResultSet rs = stmt.executeQuery("PRAGMA integrity_check;")) {
                if (!rs.next() || !"ok".equalsIgnoreCase(rs.getString(1))) {
                    throw new PersistenceException("SQLite integrity check failed for " + sqliteFile.getFileName());
                }
            }

            int version = readUserVersion(conn);
            if (version > SchemaMigrator.TARGET_VERSION) {
                throw new PersistenceException(
                        "Unsupported future schema version (" + version + ") in " + sqliteFile.getFileName());
            }
            if (version < minVersion || version > maxVersion) {
                throw new PersistenceException(
                        "Incompatible schema version (" + version + ") in " + sqliteFile.getFileName()
                                + "; expected " + minVersion + ".." + maxVersion + ".");
            }

            Set<String> presentTables = new HashSet<>();
            try (ResultSet rs = stmt.executeQuery(
                    "SELECT name FROM sqlite_master WHERE type = 'table';")) {
                while (rs.next()) {
                    presentTables.add(rs.getString(1));
                }
            }
            List<String> requiredTables = version >= 2 ? REQUIRED_TABLES_V2 : REQUIRED_TABLES_V1;
            for (String required : requiredTables) {
                if (!presentTables.contains(required)) {
                    throw new PersistenceException(
                            "Invalid TIBEB database file: missing required table '" + required + "'.");
                }
            }
        } catch (SQLException ex) {
            throw new PersistenceException(
                    "File is not a valid readable SQLite TIBEB database: " + sqliteFile.getFileName(), ex);
        }
    }

    private static int readUserVersion(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("PRAGMA user_version;")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private static void moveWithAtomicFallback(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void cleanupQuietly(Path path) {
        if (path != null) {
            try {
                Files.deleteIfExists(path);
            } catch (IOException ignored) {
                // Best-effort cleanup
            }
        }
    }
}
