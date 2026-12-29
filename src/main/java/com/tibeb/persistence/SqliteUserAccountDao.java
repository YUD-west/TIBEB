package com.tibeb.persistence;

import com.tibeb.domain.PersistenceException;
import com.tibeb.domain.UserAccount;
import com.tibeb.domain.ValidationException;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * SQLite JDBC implementation of UserAccountDao.
 */
public class SqliteUserAccountDao implements UserAccountDao {

    private final TransactionManager tx;

    public SqliteUserAccountDao(TransactionManager tx) {
        this.tx = tx;
    }

    private static final String INSERT_SQL = """
            INSERT INTO user_accounts (
                email, password_hash, full_name, role, email_verified,
                active, failed_login_attempts, locked_until, created_at, updated_at
            ) VALUES (?, ?, ?, 'USER', ?, ?, ?, ?, ?, ?)
            """;

    @Override
    public UserAccount insert(UserAccount user) {
        if (user == null) {
            throw new ValidationException("User details are required.");
        }
        user.validate();
        Instant now = Instant.now();
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        long id = JdbcSupport.insertAndReturnId(tx, INSERT_SQL,
                ps -> bindInsert(ps, user, now),
                "Failed to register user account");
        user.setId(id);
        return user;
    }

    static void bindInsert(PreparedStatement ps, UserAccount user, Instant now) throws SQLException {
        ps.setString(1, user.getEmail());
        JdbcSupport.setNullableString(ps, 2, user.getPasswordHash());
        ps.setString(3, user.getFullName());
        ps.setInt(4, user.isEmailVerified() ? 1 : 0);
        ps.setInt(5, user.isActive() ? 1 : 0);
        ps.setInt(6, user.getFailedLoginAttempts());
        JdbcSupport.setNullableString(ps, 7,
                user.getLockedUntil() == null ? null : user.getLockedUntil().toString());
        ps.setString(8, now.toString());
        ps.setString(9, now.toString());
    }

    @Override
    public Optional<UserAccount> findById(Long id) {
        if (id == null || id <= 0L) {
            return Optional.empty();
        }
        return JdbcSupport.queryOne(tx,
                "SELECT * FROM user_accounts WHERE id = ?",
                ps -> ps.setLong(1, id),
                SqliteUserAccountDao::mapRow);
    }

    @Override
    public Optional<UserAccount> findByEmail(String email) {
        String norm = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        if (norm.isEmpty()) {
            return Optional.empty();
        }
        return JdbcSupport.queryOne(tx,
                "SELECT * FROM user_accounts WHERE lower(trim(email)) = ?",
                ps -> ps.setString(1, norm),
                SqliteUserAccountDao::mapRow);
    }

    @Override
    public List<UserAccount> findAll() {
        return JdbcSupport.queryList(tx,
                "SELECT * FROM user_accounts ORDER BY email COLLATE NOCASE ASC",
                null,
                SqliteUserAccountDao::mapRow);
    }

    @Override
    public void updateProfile(long userId, String fullName) {
        int updated = JdbcSupport.executeUpdate(tx,
                "UPDATE user_accounts SET full_name = ?, updated_at = ? WHERE id = ?",
                ps -> {
                    ps.setString(1, fullName == null ? "" : fullName.trim());
                    ps.setString(2, Instant.now().toString());
                    ps.setLong(3, userId);
                },
                "Failed to update user profile");
        if (updated == 0) {
            throw new PersistenceException("User account not found with id=" + userId);
        }
    }

    @Override
    public void updateEmail(long userId, String email, boolean emailVerified) {
        String norm = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        int updated = JdbcSupport.executeUpdate(tx,
                "UPDATE user_accounts SET email = ?, email_verified = ?, updated_at = ? WHERE id = ?",
                ps -> {
                    ps.setString(1, norm);
                    ps.setInt(2, emailVerified ? 1 : 0);
                    ps.setString(3, Instant.now().toString());
                    ps.setLong(4, userId);
                },
                "Failed to update user email");
        if (updated == 0) {
            throw new PersistenceException("User account not found with id=" + userId);
        }
    }

    @Override
    public void updatePasswordHash(long userId, String newPasswordHash) {
        int updated = JdbcSupport.executeUpdate(tx,
                "UPDATE user_accounts SET password_hash = ?, updated_at = ? WHERE id = ?",
                ps -> {
                    ps.setString(1, newPasswordHash);
                    ps.setString(2, Instant.now().toString());
                    ps.setLong(3, userId);
                },
                "Failed to update user password");
        if (updated == 0) {
            throw new PersistenceException("User account not found with id=" + userId);
        }
    }

    @Override
    public void updateActive(long userId, boolean active) {
        int updated = JdbcSupport.executeUpdate(tx,
                "UPDATE user_accounts SET active = ?, updated_at = ? WHERE id = ?",
                ps -> {
                    ps.setInt(1, active ? 1 : 0);
                    ps.setString(2, Instant.now().toString());
                    ps.setLong(3, userId);
                },
                "Failed to update user active state");
        if (updated == 0) {
            throw new PersistenceException("User account not found with id=" + userId);
        }
    }

    @Override
    public void recordFailedLogin(long userId, int attempts, Instant lockedUntil) {
        JdbcSupport.executeUpdate(tx,
                "UPDATE user_accounts SET failed_login_attempts = ?, locked_until = ?, updated_at = ? WHERE id = ?",
                ps -> {
                    ps.setInt(1, attempts);
                    JdbcSupport.setNullableString(ps, 2, lockedUntil == null ? null : lockedUntil.toString());
                    ps.setString(3, Instant.now().toString());
                    ps.setLong(4, userId);
                },
                "Failed to update user login lockout state");
    }

    @Override
    public void resetLoginFailures(long userId) {
        JdbcSupport.executeUpdate(tx,
                "UPDATE user_accounts SET failed_login_attempts = 0, locked_until = NULL, updated_at = ? WHERE id = ?",
                ps -> {
                    ps.setString(1, Instant.now().toString());
                    ps.setLong(2, userId);
                },
                "Failed to reset user login failures");
    }

    static UserAccount mapRow(ResultSet rs) throws SQLException {
        return new UserAccount(
                rs.getLong("id"),
                rs.getString("email"),
                rs.getString("password_hash"),
                rs.getString("full_name"),
                rs.getInt("email_verified") == 1,
                rs.getInt("active") == 1,
                rs.getInt("failed_login_attempts"),
                JdbcSupport.getNullableInstant(rs, "locked_until"),
                JdbcSupport.getInstant(rs, "created_at"),
                JdbcSupport.getInstant(rs, "updated_at")
        );
    }
}
