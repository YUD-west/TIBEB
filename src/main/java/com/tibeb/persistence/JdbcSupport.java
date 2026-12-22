package com.tibeb.persistence;

import com.tibeb.domain.DuplicateOrConflictException;
import com.tibeb.domain.PersistenceException;
import com.tibeb.domain.TibebException;
import com.tibeb.domain.ValidationException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Shared JDBC query, mutation, mapping, and SQLite exception-translation helpers.
 */
final class JdbcSupport {

    @FunctionalInterface
    interface StatementBinder {
        void bind(PreparedStatement ps) throws SQLException;
    }

    @FunctionalInterface
    interface RowMapper<T> {
        T map(ResultSet rs) throws SQLException;
    }

    private JdbcSupport() {
    }

    static long insertAndReturnId(TransactionManager tx, String sql, StatementBinder binder, String errorContext) {
        return tx.inWriteTransaction(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                binder.bind(ps);
                int affected = ps.executeUpdate();
                if (affected != 1) {
                    throw new PersistenceException(errorContext + ": expected 1 inserted row, got " + affected);
                }
                return extractGeneratedId(conn, ps, errorContext);
            }
        });
    }

    static long extractGeneratedId(Connection conn, PreparedStatement ps, String errorContext) throws SQLException {
        try (ResultSet keys = ps.getGeneratedKeys()) {
            if (keys.next()) {
                return keys.getLong(1);
            }
        }
        // Fallback for drivers/tables where last_insert_rowid() is needed
        try (Statement idStmt = conn.createStatement();
             ResultSet rs = idStmt.executeQuery("SELECT last_insert_rowid();")) {
            if (rs.next()) {
                return rs.getLong(1);
            }
        }
        throw new PersistenceException(errorContext + ": could not retrieve generated primary key.");
    }

    static int executeUpdate(TransactionManager tx, String sql, StatementBinder binder, String errorContext) {
        return tx.inWriteTransaction(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                binder.bind(ps);
                return ps.executeUpdate();
            }
        });
    }

    static <T> Optional<T> queryOne(TransactionManager tx, String sql, StatementBinder binder, RowMapper<T> mapper) {
        return tx.inReadOnly(conn -> queryOne(conn, sql, binder, mapper));
    }

    static <T> Optional<T> queryOne(Connection conn, String sql, StatementBinder binder, RowMapper<T> mapper)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            if (binder != null) {
                binder.bind(ps);
            }
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapper.map(rs));
                }
                return Optional.empty();
            }
        }
    }

    static <T> List<T> queryList(TransactionManager tx, String sql, StatementBinder binder, RowMapper<T> mapper) {
        return tx.inReadOnly(conn -> queryList(conn, sql, binder, mapper));
    }

    static <T> List<T> queryList(Connection conn, String sql, StatementBinder binder, RowMapper<T> mapper)
            throws SQLException {
        List<T> rows = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            if (binder != null) {
                binder.bind(ps);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(mapper.map(rs));
                }
            }
        }
        return rows;
    }

    static TibebException translateSqlException(SQLException ex, String contextMessage) {
        String msg = ex.getMessage() != null ? ex.getMessage() : "";
        String upper = msg.toUpperCase(Locale.ROOT);

        if (upper.contains("UNIQUE CONSTRAINT FAILED")) {
            return new DuplicateOrConflictException(
                    contextMessage + ": duplicate record violates uniqueness (" + msg + ").", ex);
        }
        if (upper.contains("FOREIGN KEY CONSTRAINT FAILED")) {
            return new DuplicateOrConflictException(
                    contextMessage + ": operation blocked because referenced or dependent records exist.", ex);
        }
        if (upper.contains("SQLITE_CONSTRAINT_TRIGGER") || upper.contains("ABORT")
                || upper.contains("CANNOT ")) {
            return new DuplicateOrConflictException(msg, ex);
        }
        if (upper.contains("CHECK CONSTRAINT FAILED") || upper.contains("NOT NULL CONSTRAINT FAILED")) {
            return new ValidationException(contextMessage + ": invalid or missing required data (" + msg + ").");
        }
        return new PersistenceException(contextMessage + ": " + msg, ex);
    }

    static void setNullableLong(PreparedStatement ps, int index, Long value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.INTEGER);
        } else {
            ps.setLong(index, value);
        }
    }

    static void setNullableString(PreparedStatement ps, int index, String value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.VARCHAR);
        } else {
            ps.setString(index, value);
        }
    }

    static Long getNullableLong(ResultSet rs, String column) throws SQLException {
        long val = rs.getLong(column);
        return rs.wasNull() ? null : val;
    }

    static Instant getInstant(ResultSet rs, String column) throws SQLException {
        return Instant.parse(rs.getString(column));
    }

    static Instant getNullableInstant(ResultSet rs, String column) throws SQLException {
        String text = rs.getString(column);
        return text == null ? null : Instant.parse(text);
    }
}
