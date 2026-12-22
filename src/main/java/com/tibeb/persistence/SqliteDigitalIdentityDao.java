package com.tibeb.persistence;

import com.tibeb.domain.DigitalIdentity;
import com.tibeb.domain.IdentityStatus;
import com.tibeb.domain.PersistenceException;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * SQLite JDBC implementation of DigitalIdentityDao.
 */
public class SqliteDigitalIdentityDao implements DigitalIdentityDao {

    private final TransactionManager tx;

    public SqliteDigitalIdentityDao(TransactionManager tx) {
        this.tx = tx;
    }

    @Override
    public DigitalIdentity insert(DigitalIdentity identity) {
        identity.validate();
        Instant now = Instant.now();
        Instant issuedAt = identity.getIssuedAt() != null ? identity.getIssuedAt() : now;
        identity.setIssuedAt(issuedAt);
        identity.setCreatedAt(issuedAt);
        identity.setUpdatedAt(now);
        String sql = """
                INSERT INTO digital_identities (
                    product_id, passport_code, qr_payload, payload_checksum, status, issued_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                """;
        long id = JdbcSupport.insertAndReturnId(tx, sql, ps -> {
            ps.setLong(1, identity.getProductId());
            ps.setString(2, identity.getPassportCode());
            ps.setString(3, identity.getQrPayload());
            ps.setString(4, identity.getPayloadChecksum());
            ps.setString(5, identity.getStatus().name());
            ps.setString(6, issuedAt.toString());
            ps.setString(7, now.toString());
        }, "Failed to issue digital product identity");
        identity.setId(id);
        return identity;
    }

    @Override
    public void updatePayloadAndChecksum(long identityId, String qrPayload, String payloadChecksum) {
        String sql = """
                UPDATE digital_identities
                SET qr_payload = ?, payload_checksum = ?, updated_at = ?
                WHERE id = ?
                """;
        int updated = JdbcSupport.executeUpdate(tx, sql, ps -> {
            ps.setString(1, qrPayload);
            ps.setString(2, payloadChecksum);
            ps.setString(3, Instant.now().toString());
            ps.setLong(4, identityId);
        }, "Failed to update digital identity QR payload");
        if (updated == 0) {
            throw new PersistenceException("Digital identity not found with id=" + identityId);
        }
    }

    @Override
    public void updateStatus(long identityId, IdentityStatus status) {
        int updated = JdbcSupport.executeUpdate(tx,
                "UPDATE digital_identities SET status = ?, updated_at = ? WHERE id = ?",
                ps -> {
                    ps.setString(1, status.name());
                    ps.setString(2, Instant.now().toString());
                    ps.setLong(3, identityId);
                },
                "Failed to update digital identity status");
        if (updated == 0) {
            throw new PersistenceException("Digital identity not found with id=" + identityId);
        }
    }

    @Override
    public Optional<DigitalIdentity> findById(Long id) {
        return JdbcSupport.queryOne(tx,
                "SELECT * FROM digital_identities WHERE id = ?",
                ps -> ps.setLong(1, id),
                SqliteDigitalIdentityDao::mapRow);
    }

    @Override
    public Optional<DigitalIdentity> findByProductId(long productId) {
        return JdbcSupport.queryOne(tx,
                "SELECT * FROM digital_identities WHERE product_id = ?",
                ps -> ps.setLong(1, productId),
                SqliteDigitalIdentityDao::mapRow);
    }

    @Override
    public Optional<DigitalIdentity> findByPassportCode(String passportCode) {
        return JdbcSupport.queryOne(tx,
                "SELECT * FROM digital_identities WHERE passport_code = ? COLLATE NOCASE",
                ps -> ps.setString(1, passportCode == null ? "" : passportCode.trim()),
                SqliteDigitalIdentityDao::mapRow);
    }

    @Override
    public List<DigitalIdentity> findAll() {
        return JdbcSupport.queryList(tx,
                "SELECT * FROM digital_identities ORDER BY issued_at DESC, id DESC",
                null,
                SqliteDigitalIdentityDao::mapRow);
    }

    static DigitalIdentity mapRow(ResultSet rs) throws SQLException {
        return new DigitalIdentity(
                rs.getLong("id"),
                rs.getLong("product_id"),
                rs.getString("passport_code"),
                rs.getString("qr_payload"),
                rs.getString("payload_checksum"),
                IdentityStatus.valueOf(rs.getString("status")),
                JdbcSupport.getInstant(rs, "issued_at"),
                JdbcSupport.getInstant(rs, "updated_at")
        );
    }
}
