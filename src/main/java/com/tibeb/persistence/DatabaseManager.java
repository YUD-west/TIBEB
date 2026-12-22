package com.tibeb.persistence;

import com.tibeb.domain.PersistenceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.sqlite.SQLiteConfig;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Manages SQLite JDBC connections, WAL setup, per-connection pragmas,
 * startup interrupted-restore recovery, and exclusive maintenance locking.
 */
public class DatabaseManager implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(DatabaseManager.class);

    private final Path dataDirectory;
    private final Path databasePath;
    private final Path backupsDirectory;
    private final ReentrantReadWriteLock maintenanceLock = new ReentrantReadWriteLock();
    private final Set<Connection> activePhysicalConnections =
            Collections.newSetFromMap(new ConcurrentHashMap<>());
    private volatile boolean initialized;

    public DatabaseManager() {
        this(resolveDefaultDataDirectory());
    }

    public DatabaseManager(Path dataDirectory) {
        this(dataDirectory, dataDirectory.resolve("tibeb.db"));
    }

    public DatabaseManager(Path dataDirectory, Path databasePath) {
        this.dataDirectory = dataDirectory.toAbsolutePath().normalize();
        this.databasePath = databasePath.toAbsolutePath().normalize();
        this.backupsDirectory = this.dataDirectory.resolve("backups");
    }

    public static Path resolveDefaultDataDirectory() {
        String localAppData = System.getenv("LOCALAPPDATA");
        if (localAppData != null && !localAppData.isBlank()) {
            return Paths.get(localAppData, "TIBEB");
        }
        return Paths.get(System.getProperty("user.home"), ".tibeb");
    }

    public Path getDataDirectory() {
        return dataDirectory;
    }

    public Path getDatabasePath() {
        return databasePath;
    }

    public Path getBackupsDirectory() {
        return backupsDirectory;
    }

    public ReentrantReadWriteLock.WriteLock acquireMaintenanceLock() {
        ReentrantReadWriteLock.WriteLock lock = maintenanceLock.writeLock();
        lock.lock();
        return lock;
    }

    /**
     * Prepares directories, recovers any interrupted restore artifacts, configures WAL mode,
     * and applies schema initialization/migrations.
     */
    public void initialize() {
        ReentrantReadWriteLock.WriteLock writeLock = maintenanceLock.writeLock();
        writeLock.lock();
        try {
            Files.createDirectories(dataDirectory);
            Files.createDirectories(backupsDirectory);
            recoverInterruptedRestoreIfNeeded();
            configureWalMode();
            initialized = true;
            new SchemaMigrator(this).migrateIfNeeded();
        } catch (IOException ex) {
            throw new PersistenceException("Failed to prepare TIBEB database directories.", ex);
        } finally {
            writeLock.unlock();
        }
    }

    public void recoverInterruptedRestoreIfNeeded() throws IOException {
        Path prevTmp = getPreviousBackupTempPath();
        Path restoreTmp = getRestoreStagingTempPath();

        if (!Files.exists(databasePath) && Files.exists(prevTmp)) {
            LOG.warn("Main database missing while interrupted-restore backup {} exists; recovering.", prevTmp);
            deleteWalSidecarFiles();
            Files.move(prevTmp, databasePath, StandardCopyOption.REPLACE_EXISTING);
        }
        if (Files.exists(restoreTmp)) {
            LOG.warn("Removing leftover restore staging artifact {}.", restoreTmp);
            Files.deleteIfExists(restoreTmp);
        }
    }

    public Path getPreviousBackupTempPath() {
        return databasePath.resolveSibling(databasePath.getFileName().toString() + ".prev.tmp");
    }

    public Path getRestoreStagingTempPath() {
        return databasePath.resolveSibling(databasePath.getFileName().toString() + ".restore.tmp");
    }

    public void deleteWalSidecarFiles() throws IOException {
        Files.deleteIfExists(databasePath.resolveSibling(databasePath.getFileName().toString() + "-wal"));
        Files.deleteIfExists(databasePath.resolveSibling(databasePath.getFileName().toString() + "-shm"));
    }

    public void configureWalMode() {
        Connection conn = openPhysicalConnection(false);
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("PRAGMA journal_mode = WAL;");
            stmt.execute("PRAGMA synchronous = NORMAL;");
        } catch (SQLException ex) {
            throw new PersistenceException("Failed to configure SQLite WAL mode.", ex);
        } finally {
            activePhysicalConnections.remove(conn);
            try {
                conn.close();
            } catch (SQLException ignored) {
                // Best-effort close
            }
        }
    }

    /**
     * Opens a connection configured with foreign keys, busy timeout, and TransactionMode.IMMEDIATE.
     * Callers must close the connection (try-with-resources).
     */
    public Connection openConnection() {
        maintenanceLock.readLock().lock();
        try {
            Connection physical = openPhysicalConnection(false);
            return wrapTrackedConnection(physical);
        } catch (RuntimeException ex) {
            maintenanceLock.readLock().unlock();
            throw ex;
        }
    }

    /**
     * Opens an independent read-only connection against any SQLite file (e.g., validating backups).
     */
    public static Connection openReadOnlyConnection(Path sqliteFile) throws SQLException {
        SQLiteConfig config = new SQLiteConfig();
        config.setReadOnly(true);
        config.setBusyTimeout(5000);
        return DriverManager.getConnection("jdbc:sqlite:" + sqliteFile.toAbsolutePath(), config.toProperties());
    }

    private Connection openPhysicalConnection(boolean readOnly) {
        SQLiteConfig config = new SQLiteConfig();
        config.enforceForeignKeys(true);
        config.setBusyTimeout(5000);
        config.setTransactionMode(SQLiteConfig.TransactionMode.IMMEDIATE);
        if (readOnly) {
            config.setReadOnly(true);
        }
        try {
            Connection conn = DriverManager.getConnection(
                    "jdbc:sqlite:" + databasePath, config.toProperties());
            activePhysicalConnections.add(conn);
            return conn;
        } catch (SQLException ex) {
            throw new PersistenceException("Failed to open SQLite connection at " + databasePath, ex);
        }
    }

    private Connection wrapTrackedConnection(Connection physical) {
        java.util.concurrent.atomic.AtomicBoolean closed = new java.util.concurrent.atomic.AtomicBoolean(false);
        return (Connection) Proxy.newProxyInstance(
                DatabaseManager.class.getClassLoader(),
                new Class<?>[]{Connection.class},
                (proxy, method, args) -> {
                    if ("close".equals(method.getName())) {
                        if (closed.compareAndSet(false, true)) {
                            try {
                                physical.close();
                            } finally {
                                activePhysicalConnections.remove(physical);
                                maintenanceLock.readLock().unlock();
                            }
                        }
                        return null;
                    }
                    try {
                        return method.invoke(physical, args);
                    } catch (java.lang.reflect.InvocationTargetException ite) {
                        throw ite.getCause();
                    }
                });
    }

    /**
     * Closes all tracked open connections. Caller must hold the maintenance write lock.
     */
    public void shutdownConnections() {
        for (Connection conn : activePhysicalConnections) {
            try {
                if (!conn.isClosed()) {
                    conn.close();
                }
            } catch (SQLException ex) {
                LOG.warn("Error closing active SQLite connection during maintenance.", ex);
            } finally {
                activePhysicalConnections.remove(conn);
            }
        }
    }

    public boolean isInitialized() {
        return initialized;
    }

    @Override
    public void close() {
        ReentrantReadWriteLock.WriteLock writeLock = maintenanceLock.writeLock();
        writeLock.lock();
        try {
            shutdownConnections();
            initialized = false;
        } finally {
            writeLock.unlock();
        }
    }
}
