package com.tibeb.persistence;

import com.tibeb.domain.PersistenceException;
import com.tibeb.domain.TibebException;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * Executes multi-statement write transactions using SQLiteConfig TransactionMode.IMMEDIATE
 * via standard JDBC setAutoCommit(false) / commit() / rollback().
 */
public class TransactionManager {

    private final DatabaseManager databaseManager;

    public TransactionManager(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    @FunctionalInterface
    public interface SqlWork<T> {
        T execute(Connection conn) throws SQLException;
    }

    @FunctionalInterface
    public interface SqlVoidWork {
        void execute(Connection conn) throws SQLException;
    }

    public <T> T inWriteTransaction(SqlWork<T> work) {
        try (Connection conn = databaseManager.openConnection()) {
            conn.setAutoCommit(false);
            try {
                T result = work.execute(conn);
                conn.commit();
                return result;
            } catch (Throwable ex) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackEx) {
                    ex.addSuppressed(rollbackEx);
                }
                if (ex instanceof TibebException tibebEx) {
                    throw tibebEx;
                }
                if (ex instanceof SQLException sqlEx) {
                    throw JdbcSupport.translateSqlException(sqlEx, "Database transaction failed");
                }
                throw new PersistenceException("Unexpected error during database transaction.", ex);
            } finally {
                try {
                    conn.setAutoCommit(true);
                } catch (SQLException ignored) {
                    // Connection is closing via try-with-resources.
                }
            }
        } catch (SQLException ex) {
            throw JdbcSupport.translateSqlException(ex, "Failed to manage database transaction");
        }
    }

    public void inWriteTransactionVoid(SqlVoidWork work) {
        inWriteTransaction(conn -> {
            work.execute(conn);
            return null;
        });
    }

    public <T> T inReadOnly(SqlWork<T> work) {
        try (Connection conn = databaseManager.openConnection()) {
            conn.setAutoCommit(true);
            return work.execute(conn);
        } catch (SQLException ex) {
            throw JdbcSupport.translateSqlException(ex, "Database read query failed");
        }
    }
}
