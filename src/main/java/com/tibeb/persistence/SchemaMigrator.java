package com.tibeb.persistence;

import com.tibeb.domain.PersistenceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Manages PRAGMA user_version schema initialization, forward migrations with WAL-safe pre-migration
 * backups, and rejection of unsupported future schema versions.
 */
public class SchemaMigrator {

    public static final int TARGET_VERSION = 2;

    private static final Logger LOG = LoggerFactory.getLogger(SchemaMigrator.class);
    private static final String SCHEMA_RESOURCE = "/db/schema.sql";
    private static final String MIGRATION_V2_RESOURCE = "/db/migration_v2.sql";
    private static final List<String> DEFAULT_CATEGORIES = List.of(
            "Traditional Weaving",
            "Pottery",
            "Wood Carving",
            "Metalwork & Crosses",
            "Basketry",
            "Leatherwork",
            "Jewelry",
            "Traditional Painting & Manuscripts",
            "Other"
    );

    private final DatabaseManager databaseManager;
    private final TransactionManager transactionManager;

    public SchemaMigrator(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
        this.transactionManager = new TransactionManager(databaseManager);
    }

    public void migrateIfNeeded() {
        int currentVersion = readUserVersion();
        if (currentVersion > TARGET_VERSION) {
            throw new PersistenceException(
                    "Database schema version (" + currentVersion + ") is newer than supported version ("
                            + TARGET_VERSION + "). Please upgrade TIBEB before opening this database.");
        }
        if (currentVersion == TARGET_VERSION) {
            return;
        }
        if (currentVersion == 0) {
            initializeVersionOne();
            return;
        }

        // Forward migration path for future versions (1 <= currentVersion < TARGET_VERSION)
        String timestamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").format(LocalDateTime.now());
        Path preMigrationBackup = databaseManager.getBackupsDirectory()
                .resolve("tibeb-pre-v" + TARGET_VERSION + "-" + timestamp + ".db");
        new BackupManager(databaseManager).createBackup(preMigrationBackup);
        LOG.info("Created pre-migration WAL backup at {}", preMigrationBackup);

        if (currentVersion < 2) {
            applyMigrationV2(currentVersion);
        }
    }

    private void applyMigrationV2(int fromVersion) {
        String script = loadScriptResource(MIGRATION_V2_RESOURCE);
        List<String> statements = SqlScriptSplitter.splitStatements(script);
        transactionManager.inWriteTransactionVoid(conn -> {
            try (Statement stmt = conn.createStatement()) {
                for (String sql : statements) {
                    stmt.execute(sql);
                }
                stmt.execute("PRAGMA user_version = 2;");
            }
        });
        LOG.info("Migrated TIBEB SQLite schema from version {} to version 2.", fromVersion);
    }

    private int readUserVersion() {
        return transactionManager.inReadOnly(conn -> {
            try (Statement stmt = conn.createStatement();
                 ResultSet rs = stmt.executeQuery("PRAGMA user_version;")) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
                return 0;
            }
        });
    }

    private void initializeVersionOne() {
        String script = loadScriptResource(SCHEMA_RESOURCE);
        List<String> statements = SqlScriptSplitter.splitStatements(script);
        transactionManager.inWriteTransactionVoid(conn -> {
            try (Statement stmt = conn.createStatement()) {
                for (String sql : statements) {
                    stmt.execute(sql);
                }
            }
            seedInitialCraftCategories(conn);
            try (Statement stmt = conn.createStatement()) {
                stmt.execute("PRAGMA user_version = " + TARGET_VERSION + ";");
            }
        });
        LOG.info("Initialized TIBEB SQLite schema at version {}.", TARGET_VERSION);
    }

    private void seedInitialCraftCategories(Connection conn) throws SQLException {
        String now = Instant.now().toString();
        String sql = "INSERT OR IGNORE INTO craft_categories "
                + "(name, description, is_system, status, created_at, updated_at) "
                + "VALUES (?, ?, 1, 'ACTIVE', ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (String category : DEFAULT_CATEGORIES) {
                ps.setString(1, category);
                ps.setString(2, "Standard Ethiopian craft category");
                ps.setString(3, now);
                ps.setString(4, now);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private String loadScriptResource(String resourcePath) {
        try (InputStream is = SchemaMigrator.class.getResourceAsStream(resourcePath)) {
            if (is == null) {
                throw new PersistenceException("Missing database schema resource: " + resourcePath);
            }
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new PersistenceException("Failed to read database schema resource: " + resourcePath, ex);
        }
    }
}
