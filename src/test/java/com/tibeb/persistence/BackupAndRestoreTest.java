package com.tibeb.persistence;

import com.tibeb.domain.ArchivalStatus;
import com.tibeb.domain.Artisan;
import com.tibeb.domain.PersistenceException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BackupAndRestoreTest {

    @TempDir
    Path tempDir;

    private DatabaseManager db;
    private SqliteArtisanDao artisanDao;
    private BackupManager backupManager;

    @BeforeEach
    void setUp() {
        db = new DatabaseManager(tempDir);
        db.initialize();
        artisanDao = new SqliteArtisanDao(new TransactionManager(db));
        backupManager = new BackupManager(db);
    }

    @AfterEach
    void tearDown() {
        if (db != null) {
            db.close();
        }
    }

    @Test
    void createsWalSafeStandaloneBackupPreservingUncheckpointedWalWritesAndRestoresCleanly() throws Exception {
        artisanDao.insert(new Artisan(
                null, "ART-1", "Original Artisan", "Amhara", "Gondar", "Weaving", 10,
                "", "", ArchivalStatus.ACTIVE, null, null));

        // Verify uncheckpointed WAL writes are captured in standalone backup without needing -wal/-shm
        Path backupFile = tempDir.resolve("exports").resolve("tibeb-snapshot.db");
        backupManager.createBackup(backupFile);
        assertTrue(Files.isRegularFile(backupFile));

        Path isolatedCopy = tempDir.resolve("isolated-verify").resolve("standalone.db");
        Files.createDirectories(isolatedCopy.getParent());
        Files.copy(backupFile, isolatedCopy);
        assertFalse(Files.exists(isolatedCopy.resolveSibling("standalone.db-wal")));
        try (Connection c = DatabaseManager.openReadOnlyConnection(isolatedCopy);
             Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM artisans WHERE artisan_code = 'ART-1'")) {
            assertTrue(rs.next());
            assertEquals(1, rs.getInt(1));
        }

        // Mutate live database after backup
        artisanDao.insert(new Artisan(
                null, "ART-2", "Post Backup Artisan", "Oromia", "Jimma", "Pottery", 5,
                "", "", ArchivalStatus.ACTIVE, null, null));
        assertEquals(2, artisanDao.findAll().size());

        // Restore snapshot and confirm live DB matches snapshot and cleans up prev.tmp
        backupManager.restoreBackup(backupFile);
        assertEquals(1, artisanDao.findAll().size());
        assertEquals("ART-1", artisanDao.findAll().getFirst().getArtisanCode());
        assertFalse(Files.exists(db.getPreviousBackupTempPath()));
    }

    @Test
    void rejectsBusyWalCheckpointCleanlyWhenConcurrentReaderPinsOldWalFrame() throws Exception {
        artisanDao.insert(new Artisan(
                null, "ART-PIN", "Pinned Artisan", "Amhara", "Gondar", "Weaving", 4,
                "", "", ArchivalStatus.ACTIVE, null, null));

        // Open an external read snapshot on a separate connection before committing a newer WAL frame
        try (Connection reader = DriverManager.getConnection("jdbc:sqlite:" + db.getDatabasePath());
             Statement readStmt = reader.createStatement()) {
            readStmt.execute("BEGIN;");
            try (ResultSet rs = readStmt.executeQuery("SELECT COUNT(*) FROM artisans")) {
                assertTrue(rs.next());
            }

            // Commit a newer frame in WAL while reader still holds the older WAL snapshot
            artisanDao.insert(new Artisan(
                    null, "ART-NEW", "Newer WAL Frame", "Oromia", "Jimma", "Pottery", 6,
                    "", "", ArchivalStatus.ACTIVE, null, null));

            Path blockedBackup = tempDir.resolve("exports").resolve("busy-blocked.db");
            PersistenceException ex = assertThrows(PersistenceException.class,
                    () -> backupManager.createBackup(blockedBackup));
            assertTrue(ex.getMessage().toLowerCase().contains("busy"));
            assertFalse(Files.exists(blockedBackup));

            readStmt.execute("COMMIT;");
        }
    }

    @Test
    void rollsBackToPreviousDatabaseAfterAnyPostSwapFailure() {
        artisanDao.insert(new Artisan(
                null, "ART-1", "State One Artisan", "Amhara", "Gondar", "Weaving", 10,
                "", "", ArchivalStatus.ACTIVE, null, null));
        Path snapshotOne = tempDir.resolve("exports").resolve("state-one.db");
        backupManager.createBackup(snapshotOne);

        // Advance live database to State 2
        artisanDao.insert(new Artisan(
                null, "ART-2", "State Two Artisan", "Oromia", "Jimma", "Pottery", 8,
                "", "", ArchivalStatus.ACTIVE, null, null));
        assertEquals(2, artisanDao.findAll().size());

        // Inject a post-WAL-configuration failure (runs AFTER configureWalMode and validateSqliteFile)
        PersistenceException thrown = assertThrows(PersistenceException.class, () ->
                backupManager.restoreBackup(snapshotOne, () -> {
                    assertEquals(1, artisanDao.findAll().size());
                    throw new PersistenceException("Simulated post-WAL validation failure");
                }));
        assertTrue(thrown.getMessage().contains("Simulated post-WAL validation failure"));

        // Verify previous State 2 database was automatically restored and remains intact and writable
        assertEquals(2, artisanDao.findAll().size());
        assertFalse(Files.exists(db.getRestoreStagingTempPath()));
        assertFalse(Files.exists(db.getPreviousBackupTempPath()));

        artisanDao.insert(new Artisan(
                null, "ART-3", "Post Rollback Write", "Tigray", "Axum", "Metalwork", 3,
                "", "", ArchivalStatus.ACTIVE, null, null));
        assertEquals(3, artisanDao.findAll().size());
    }

    @Test
    void abortsRestoreBeforeDeletingWalOrModifyingDatabaseWhenSafetySnapshotFails() throws Exception {
        artisanDao.insert(new Artisan(
                null, "ART-1", "Baseline Artisan", "Amhara", "Gondar", "Weaving", 10,
                "", "", ArchivalStatus.ACTIVE, null, null));
        Path snapshotOne = tempDir.resolve("exports").resolve("baseline.db");
        backupManager.createBackup(snapshotOne);

        // Pin an older WAL snapshot with an external reader, then commit uncheckpointed WAL write
        Path walPath = db.getDatabasePath().resolveSibling(db.getDatabasePath().getFileName().toString() + "-wal");
        try (Connection reader = DriverManager.getConnection("jdbc:sqlite:" + db.getDatabasePath());
             Statement readStmt = reader.createStatement()) {
            readStmt.execute("BEGIN;");
            try (ResultSet rs = readStmt.executeQuery("SELECT COUNT(*) FROM artisans")) {
                assertTrue(rs.next());
            }

            artisanDao.insert(new Artisan(
                    null, "ART-UNCHECKPOINTED", "Uncheckpointed Artisan", "Oromia", "Jimma", "Pottery", 6,
                    "", "", ArchivalStatus.ACTIVE, null, null));
            assertTrue(Files.exists(walPath));
            assertTrue(Files.size(walPath) > 0L);

            PersistenceException ex = assertThrows(PersistenceException.class,
                    () -> backupManager.restoreBackup(snapshotOne));
            assertTrue(ex.getMessage().toLowerCase().contains("busy"));

            // Original WAL sidecar and staging state must remain intact
            assertTrue(Files.exists(walPath));
            assertFalse(Files.exists(db.getRestoreStagingTempPath()));
            assertFalse(Files.exists(db.getPreviousBackupTempPath()));

            readStmt.execute("COMMIT;");
        }

        // Verify original DB and uncheckpointed WAL write survived completely intact
        assertEquals(2, artisanDao.findAll().size());
        assertTrue(artisanDao.findByCode("ART-UNCHECKPOINTED").isPresent());
    }

    @Test
    void rejectsCorruptAndUnsupportedFutureSchemaFilesOnStartupAndRestore() throws Exception {
        Path corrupt = tempDir.resolve("corrupt.db");
        Files.writeString(corrupt, "not a sqlite database");
        assertThrows(PersistenceException.class, () -> backupManager.restoreBackup(corrupt));

        // Create a valid SQLite file with unsupported future user_version = 99
        Path futureDir = tempDir.resolve("future");
        DatabaseManager futureDb = new DatabaseManager(futureDir);
        futureDb.initialize();
        futureDb.close();

        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + futureDb.getDatabasePath());
             Statement s = c.createStatement()) {
            s.execute("PRAGMA user_version = 99;");
        }

        // Reject on restore
        assertThrows(PersistenceException.class, () -> backupManager.restoreBackup(futureDb.getDatabasePath()));

        // Reject on startup
        DatabaseManager reopeningFuture = new DatabaseManager(futureDir);
        assertThrows(PersistenceException.class, reopeningFuture::initialize);
        reopeningFuture.close();
    }

    @Test
    void recoversInterruptedReplacementFromPrevTmpOnStartup() throws Exception {
        artisanDao.insert(new Artisan(
                null, "ART-REC", "Recovered Artisan", "Sidama", "Hawassa", "Basketry", 7,
                "", "", ArchivalStatus.ACTIVE, null, null));
        db.close();

        // Simulate crash mid-swap: tibeb.db missing while tibeb.db.prev.tmp holds the valid DB
        Files.move(db.getDatabasePath(), db.getPreviousBackupTempPath());
        assertFalse(Files.exists(db.getDatabasePath()));

        DatabaseManager recovered = new DatabaseManager(tempDir);
        recovered.initialize();
        SqliteArtisanDao recoveredDao = new SqliteArtisanDao(new TransactionManager(recovered));
        assertEquals(1, recoveredDao.findAll().size());
        assertEquals("ART-REC", recoveredDao.findAll().getFirst().getArtisanCode());
        recovered.close();
    }
}
