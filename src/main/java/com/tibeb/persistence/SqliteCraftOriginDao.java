package com.tibeb.persistence;

import com.tibeb.domain.ArchivalStatus;
import com.tibeb.domain.CraftOrigin;
import com.tibeb.domain.PersistenceException;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * SQLite JDBC implementation of CraftOriginDao.
 */
public class SqliteCraftOriginDao implements CraftOriginDao {

    private static final String BASE_SELECT = """
            SELECT co.*, cc.name AS craft_category_name
            FROM craft_origins co
            JOIN craft_categories cc ON cc.id = co.craft_category_id
            """;

    private final TransactionManager tx;

    public SqliteCraftOriginDao(TransactionManager tx) {
        this.tx = tx;
    }

    @Override
    public CraftOrigin insert(CraftOrigin origin) {
        origin.validate();
        Instant now = Instant.now();
        origin.setCreatedAt(now);
        origin.setUpdatedAt(now);
        String sql = """
                INSERT INTO craft_origins (
                    origin_name, region, craft_category_id, cultural_background,
                    traditional_techniques, status, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """;
        long id = JdbcSupport.insertAndReturnId(tx, sql, ps -> {
            ps.setString(1, origin.getOriginName());
            ps.setString(2, origin.getRegion());
            ps.setLong(3, origin.getCraftCategoryId());
            ps.setString(4, origin.getCulturalBackground());
            ps.setString(5, origin.getTraditionalTechniques());
            ps.setString(6, origin.getStatus().name());
            ps.setString(7, now.toString());
            ps.setString(8, now.toString());
        }, "Failed to register craft origin");
        origin.setId(id);
        return findById(id).orElse(origin);
    }

    @Override
    public void update(CraftOrigin origin) {
        if (origin.getId() == null) {
            throw new PersistenceException("Cannot update craft origin without id.");
        }
        origin.validate();
        Instant now = Instant.now();
        origin.setUpdatedAt(now);
        String sql = """
                UPDATE craft_origins SET
                    origin_name = ?, region = ?, craft_category_id = ?,
                    cultural_background = ?, traditional_techniques = ?,
                    status = ?, updated_at = ?
                WHERE id = ?
                """;
        int updated = JdbcSupport.executeUpdate(tx, sql, ps -> {
            ps.setString(1, origin.getOriginName());
            ps.setString(2, origin.getRegion());
            ps.setLong(3, origin.getCraftCategoryId());
            ps.setString(4, origin.getCulturalBackground());
            ps.setString(5, origin.getTraditionalTechniques());
            ps.setString(6, origin.getStatus().name());
            ps.setString(7, now.toString());
            ps.setLong(8, origin.getId());
        }, "Failed to update craft origin");
        if (updated == 0) {
            throw new PersistenceException("Craft origin not found with id=" + origin.getId());
        }
    }

    @Override
    public void updateStatus(long originId, ArchivalStatus status) {
        int updated = JdbcSupport.executeUpdate(tx,
                "UPDATE craft_origins SET status = ?, updated_at = ? WHERE id = ?",
                ps -> {
                    ps.setString(1, status.name());
                    ps.setString(2, Instant.now().toString());
                    ps.setLong(3, originId);
                },
                "Failed to update craft origin status");
        if (updated == 0) {
            throw new PersistenceException("Craft origin not found with id=" + originId);
        }
    }

    @Override
    public void deleteById(long originId) {
        int deleted = JdbcSupport.executeUpdate(tx,
                "DELETE FROM craft_origins WHERE id = ?",
                ps -> ps.setLong(1, originId),
                "Failed to delete craft origin");
        if (deleted == 0) {
            throw new PersistenceException("Craft origin not found with id=" + originId);
        }
    }

    @Override
    public Optional<CraftOrigin> findById(Long id) {
        return JdbcSupport.queryOne(tx,
                BASE_SELECT + " WHERE co.id = ?",
                ps -> ps.setLong(1, id),
                SqliteCraftOriginDao::mapRow);
    }

    @Override
    public List<CraftOrigin> findAll() {
        return JdbcSupport.queryList(tx,
                BASE_SELECT + " ORDER BY co.region COLLATE NOCASE ASC, co.origin_name COLLATE NOCASE ASC",
                null,
                SqliteCraftOriginDao::mapRow);
    }

    @Override
    public List<CraftOrigin> findByStatus(ArchivalStatus status) {
        return JdbcSupport.queryList(tx,
                BASE_SELECT + " WHERE co.status = ? ORDER BY co.region COLLATE NOCASE ASC, co.origin_name COLLATE NOCASE ASC",
                ps -> ps.setString(1, status.name()),
                SqliteCraftOriginDao::mapRow);
    }

    @Override
    public List<CraftOrigin> findActiveSelectable() {
        return JdbcSupport.queryList(tx,
                BASE_SELECT + " WHERE co.status = 'ACTIVE' AND cc.status = 'ACTIVE' ORDER BY co.region COLLATE NOCASE ASC, co.origin_name COLLATE NOCASE ASC",
                null,
                SqliteCraftOriginDao::mapRow);
    }

    static CraftOrigin mapRow(ResultSet rs) throws SQLException {
        return new CraftOrigin(
                rs.getLong("id"),
                rs.getString("origin_name"),
                rs.getString("region"),
                rs.getLong("craft_category_id"),
                rs.getString("craft_category_name"),
                rs.getString("cultural_background"),
                rs.getString("traditional_techniques"),
                ArchivalStatus.valueOf(rs.getString("status")),
                JdbcSupport.getInstant(rs, "created_at"),
                JdbcSupport.getInstant(rs, "updated_at")
        );
    }
}
