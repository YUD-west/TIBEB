package com.tibeb.persistence;

import com.tibeb.domain.ExternalIdentity;
import com.tibeb.domain.PersistenceException;
import com.tibeb.domain.UserAccount;
import com.tibeb.domain.ValidationException;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

/**
 * SQLite JDBC implementation of ExternalIdentityDao.
 */
public class SqliteExternalIdentityDao implements ExternalIdentityDao {

    private final TransactionManager tx;

    public SqliteExternalIdentityDao(TransactionManager tx) {
        this.tx = tx;
    }

    private static final String INSERT_EXT_SQL = """
            INSERT INTO external_identities (
                provider, subject, email, email_verified, admin_id, user_id, created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private static final String INSERT_USER_SQL = """
            INSERT INTO user_accounts (
                email, password_hash, full_name, role, email_verified,
                active, failed_login_attempts, locked_until, created_at, updated_at
            ) VALUES (?, ?, ?, 'USER', ?, ?, ?, ?, ?, ?)
            """;

    @Override
    public Optional<ExternalIdentity> findByProviderAndSubject(String provider, String subject) {
        if (provider == null || subject == null || subject.isBlank()) {
            return Optional.empty();
        }
        return JdbcSupport.queryOne(tx,
                "SELECT * FROM external_identities WHERE provider = ? AND subject = ?",
                ps -> {
                    ps.setString(1, provider.trim().toUpperCase(Locale.ROOT));
                    ps.setString(2, subject.trim());
                },
                SqliteExternalIdentityDao::mapRow);
    }

    @Override
    public Optional<ExternalIdentity> findByAdminId(String provider, long adminId) {
        if (provider == null || adminId <= 0L) {
            return Optional.empty();
        }
        return JdbcSupport.queryOne(tx,
                "SELECT * FROM external_identities WHERE provider = ? AND admin_id = ?",
                ps -> {
                    ps.setString(1, provider.trim().toUpperCase(Locale.ROOT));
                    ps.setLong(2, adminId);
                },
                SqliteExternalIdentityDao::mapRow);
    }

    @Override
    public Optional<ExternalIdentity> findByUserId(String provider, long userId) {
        if (provider == null || userId <= 0L) {
            return Optional.empty();
        }
        return JdbcSupport.queryOne(tx,
                "SELECT * FROM external_identities WHERE provider = ? AND user_id = ?",
                ps -> {
                    ps.setString(1, provider.trim().toUpperCase(Locale.ROOT));
                    ps.setLong(2, userId);
                },
                SqliteExternalIdentityDao::mapRow);
    }

    @Override
    public ExternalIdentity insert(ExternalIdentity identity) {
        if (identity == null) {
            throw new ValidationException("External identity details are required.");
        }
        Instant now = Instant.now();
        long id = JdbcSupport.insertAndReturnId(tx, INSERT_EXT_SQL, ps -> {
            ps.setString(1, identity.provider());
            ps.setString(2, identity.subject());
            ps.setString(3, identity.email());
            ps.setInt(4, identity.emailVerified() ? 1 : 0);
            JdbcSupport.setNullableLong(ps, 5, identity.adminId());
            JdbcSupport.setNullableLong(ps, 6, identity.userId());
            ps.setString(7, now.toString());
            ps.setString(8, now.toString());
        }, "Failed to link external identity");
        return new ExternalIdentity(id, identity.provider(), identity.subject(), identity.email(),
                identity.emailVerified(), identity.adminId(), identity.userId(), now, now);
    }

    @Override
    public ExternalIdentity createUserAndLink(UserAccount newUser, String provider, String subject, String verifiedEmail) {
        if (newUser == null) {
            throw new ValidationException("User details are required.");
        }
        newUser.validate();
        return tx.inWriteTransaction(conn -> {
            Instant now = Instant.now();
            newUser.setCreatedAt(now);
            newUser.setUpdatedAt(now);
            long userId;
            try (PreparedStatement userPs = conn.prepareStatement(INSERT_USER_SQL, Statement.RETURN_GENERATED_KEYS)) {
                SqliteUserAccountDao.bindInsert(userPs, newUser, now);
                int affected = userPs.executeUpdate();
                if (affected != 1) {
                    throw new PersistenceException("Failed to create user account for Google identity.");
                }
                userId = JdbcSupport.extractGeneratedId(conn, userPs, "Failed to create user account");
                newUser.setId(userId);
            }

            ExternalIdentity link = new ExternalIdentity(
                    null, provider, subject, verifiedEmail, true, null, userId, now, now);
            long extId;
            try (PreparedStatement extPs = conn.prepareStatement(INSERT_EXT_SQL, Statement.RETURN_GENERATED_KEYS)) {
                extPs.setString(1, link.provider());
                extPs.setString(2, link.subject());
                extPs.setString(3, link.email());
                extPs.setInt(4, 1);
                JdbcSupport.setNullableLong(extPs, 5, null);
                JdbcSupport.setNullableLong(extPs, 6, userId);
                extPs.setString(7, now.toString());
                extPs.setString(8, now.toString());
                int affected = extPs.executeUpdate();
                if (affected != 1) {
                    throw new PersistenceException("Failed to record external Google identity link.");
                }
                extId = JdbcSupport.extractGeneratedId(conn, extPs, "Failed to record external identity");
            }
            return new ExternalIdentity(extId, link.provider(), link.subject(), link.email(),
                    true, null, userId, now, now);
        });
    }

    @Override
    public int deleteByAdminId(String provider, long adminId) {
        return JdbcSupport.executeUpdate(tx,
                "DELETE FROM external_identities WHERE provider = ? AND admin_id = ?",
                ps -> {
                    ps.setString(1, provider.trim().toUpperCase(Locale.ROOT));
                    ps.setLong(2, adminId);
                },
                "Failed to unlink administrator external identity");
    }

    @Override
    public int deleteByUserId(String provider, long userId) {
        return JdbcSupport.executeUpdate(tx,
                "DELETE FROM external_identities WHERE provider = ? AND user_id = ?",
                ps -> {
                    ps.setString(1, provider.trim().toUpperCase(Locale.ROOT));
                    ps.setLong(2, userId);
                },
                "Failed to unlink user external identity");
    }

    static ExternalIdentity mapRow(ResultSet rs) throws SQLException {
        return new ExternalIdentity(
                rs.getLong("id"),
                rs.getString("provider"),
                rs.getString("subject"),
                rs.getString("email"),
                rs.getInt("email_verified") == 1,
                JdbcSupport.getNullableLong(rs, "admin_id"),
                JdbcSupport.getNullableLong(rs, "user_id"),
                JdbcSupport.getInstant(rs, "created_at"),
                JdbcSupport.getInstant(rs, "updated_at")
        );
    }
}
