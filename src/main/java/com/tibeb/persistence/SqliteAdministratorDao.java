package com.tibeb.persistence;

import com.tibeb.domain.Administrator;
import com.tibeb.domain.DuplicateOrConflictException;
import com.tibeb.domain.PersistenceException;
import com.tibeb.domain.ValidationException;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * SQLite JDBC implementation of AdministratorDao.
 */
public class SqliteAdministratorDao implements AdministratorDao {

    private final TransactionManager tx;

    public SqliteAdministratorDao(TransactionManager tx) {
        this.tx = tx;
    }

    @Override
    public long countAll() {
        return JdbcSupport.queryOne(tx,
                "SELECT COUNT(*) AS cnt FROM administrators",
                null,
                rs -> rs.getLong("cnt")).orElse(0L);
    }

    @Override
    public long countActive() {
        return JdbcSupport.queryOne(tx,
                "SELECT COUNT(*) AS cnt FROM administrators WHERE active = 1",
                null,
                rs -> rs.getLong("cnt")).orElse(0L);
    }

    private static final String INSERT_SQL = """
            INSERT INTO administrators (
                username, email, email_verified, password_hash, full_name, active,
                failed_login_attempts, locked_until, created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    @Override
    public Administrator insert(Administrator admin) {
        if (admin == null) {
            throw new ValidationException("Administrator details are required.");
        }
        admin.validate();
        Instant now = Instant.now();
        admin.setCreatedAt(now);
        admin.setUpdatedAt(now);
        long id = JdbcSupport.insertAndReturnId(tx, INSERT_SQL,
                ps -> bindInsert(ps, admin, now),
                "Failed to create administrator account");
        admin.setId(id);
        return admin;
    }

    @Override
    public Administrator insertFirstIfEmpty(Administrator admin) {
        if (admin == null) {
            throw new ValidationException("Administrator details are required.");
        }
        admin.validate();
        return tx.inWriteTransaction(conn -> {
            try (PreparedStatement countStmt = conn.prepareStatement("SELECT COUNT(*) AS cnt FROM administrators");
                 ResultSet rs = countStmt.executeQuery()) {
                long existing = rs.next() ? rs.getLong("cnt") : 0L;
                if (existing > 0L) {
                    throw new DuplicateOrConflictException("Initial administrator already exists.");
                }
            }
            Instant now = Instant.now();
            admin.setCreatedAt(now);
            admin.setUpdatedAt(now);
            try (PreparedStatement insertStmt = conn.prepareStatement(INSERT_SQL, Statement.RETURN_GENERATED_KEYS)) {
                bindInsert(insertStmt, admin, now);
                int affected = insertStmt.executeUpdate();
                if (affected != 1) {
                    throw new PersistenceException("Failed to create initial administrator: expected 1 row, got " + affected);
                }
                admin.setId(JdbcSupport.extractGeneratedId(conn, insertStmt, "Failed to create initial administrator"));
                return admin;
            }
        });
    }

    private static void bindInsert(PreparedStatement ps, Administrator admin, Instant now) throws SQLException {
        ps.setString(1, admin.getUsername());
        JdbcSupport.setNullableString(ps, 2, admin.getEmail());
        ps.setInt(3, admin.isEmailVerified() ? 1 : 0);
        ps.setString(4, admin.getPasswordHash());
        ps.setString(5, admin.getFullName());
        ps.setInt(6, admin.isActive() ? 1 : 0);
        ps.setInt(7, admin.getFailedLoginAttempts());
        JdbcSupport.setNullableString(ps, 8,
                admin.getLockedUntil() == null ? null : admin.getLockedUntil().toString());
        ps.setString(9, now.toString());
        ps.setString(10, now.toString());
    }

    @Override
    public void updateProfile(long adminId, String fullName) {
        int updated = JdbcSupport.executeUpdate(tx,
                "UPDATE administrators SET full_name = ?, updated_at = ? WHERE id = ?",
                ps -> {
                    ps.setString(1, fullName == null ? "" : fullName.trim());
                    ps.setString(2, Instant.now().toString());
                    ps.setLong(3, adminId);
                },
                "Failed to update administrator profile");
        if (updated == 0) {
            throw new PersistenceException("Administrator not found with id=" + adminId);
        }
    }

    @Override
    public void updateEmail(long adminId, String email, boolean emailVerified) {
        int updated = JdbcSupport.executeUpdate(tx,
                "UPDATE administrators SET email = ?, email_verified = ?, updated_at = ? WHERE id = ?",
                ps -> {
                    JdbcSupport.setNullableString(ps, 1, email);
                    ps.setInt(2, emailVerified ? 1 : 0);
                    ps.setString(3, Instant.now().toString());
                    ps.setLong(4, adminId);
                },
                "Failed to update administrator email");
        if (updated == 0) {
            throw new PersistenceException("Administrator not found with id=" + adminId);
        }
    }

    @Override
    public void updatePasswordHash(long adminId, String newPasswordHash) {
        int updated = JdbcSupport.executeUpdate(tx,
                "UPDATE administrators SET password_hash = ?, updated_at = ? WHERE id = ?",
                ps -> {
                    ps.setString(1, newPasswordHash);
                    ps.setString(2, Instant.now().toString());
                    ps.setLong(3, adminId);
                },
                "Failed to update administrator password");
        if (updated == 0) {
            throw new PersistenceException("Administrator not found with id=" + adminId);
        }
    }

    @Override
    public void updateActive(long adminId, boolean active) {
        int updated = JdbcSupport.executeUpdate(tx,
                "UPDATE administrators SET active = ?, updated_at = ? WHERE id = ?",
                ps -> {
                    ps.setInt(1, active ? 1 : 0);
                    ps.setString(2, Instant.now().toString());
                    ps.setLong(3, adminId);
                },
                "Failed to update administrator active state");
        if (updated == 0) {
            throw new PersistenceException("Administrator not found with id=" + adminId);
        }
    }

    @Override
    public void recordFailedLogin(long adminId, int attempts, Instant lockedUntil) {
        JdbcSupport.executeUpdate(tx,
                "UPDATE administrators SET failed_login_attempts = ?, locked_until = ?, updated_at = ? WHERE id = ?",
                ps -> {
                    ps.setInt(1, attempts);
                    JdbcSupport.setNullableString(ps, 2, lockedUntil == null ? null : lockedUntil.toString());
                    ps.setString(3, Instant.now().toString());
                    ps.setLong(4, adminId);
                },
                "Failed to update failed login tracking");
    }

    @Override
    public void resetLoginFailures(long adminId) {
        JdbcSupport.executeUpdate(tx,
                "UPDATE administrators SET failed_login_attempts = 0, locked_until = NULL, updated_at = ? WHERE id = ?",
                ps -> {
                    ps.setString(1, Instant.now().toString());
                    ps.setLong(2, adminId);
                },
                "Failed to reset login failure tracking");
    }

    @Override
    public Optional<Administrator> findById(Long id) {
        return JdbcSupport.queryOne(tx,
                "SELECT * FROM administrators WHERE id = ?",
                ps -> ps.setLong(1, id),
                SqliteAdministratorDao::mapRow);
    }

    @Override
    public Optional<Administrator> findByUsername(String username) {
        return JdbcSupport.queryOne(tx,
                "SELECT * FROM administrators WHERE username = ? COLLATE NOCASE",
                ps -> ps.setString(1, username == null ? "" : username.trim()),
                SqliteAdministratorDao::mapRow);
    }

    @Override
    public Optional<Administrator> findByEmail(String email) {
        String norm = email == null ? "" : email.trim().toLowerCase(java.util.Locale.ROOT);
        if (norm.isEmpty()) {
            return Optional.empty();
        }
        return JdbcSupport.queryOne(tx,
                "SELECT * FROM administrators WHERE email IS NOT NULL AND lower(trim(email)) = ?",
                ps -> ps.setString(1, norm),
                SqliteAdministratorDao::mapRow);
    }

    @Override
    public List<Administrator> findAll() {
        return JdbcSupport.queryList(tx,
                "SELECT * FROM administrators ORDER BY username COLLATE NOCASE ASC",
                null,
                SqliteAdministratorDao::mapRow);
    }

    static Administrator mapRow(ResultSet rs) throws SQLException {
        return new Administrator(
                rs.getLong("id"),
                rs.getString("username"),
                rs.getString("email"),
                rs.getInt("email_verified") == 1,
                rs.getString("password_hash"),
                rs.getString("full_name"),
                rs.getInt("active") == 1,
                rs.getInt("failed_login_attempts"),
                JdbcSupport.getNullableInstant(rs, "locked_until"),
                JdbcSupport.getInstant(rs, "created_at"),
                JdbcSupport.getInstant(rs, "updated_at")
        );
    }
}
