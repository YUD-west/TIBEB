package com.tibeb.persistence;

import com.tibeb.domain.ArchivalStatus;
import com.tibeb.domain.CraftCategory;
import com.tibeb.domain.PersistenceException;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * SQLite JDBC implementation of CraftCategoryDao.
 */
public class SqliteCraftCategoryDao implements CraftCategoryDao {

    private final TransactionManager tx;

    public SqliteCraftCategoryDao(TransactionManager tx) {
        this.tx = tx;
    }

    @Override
    public CraftCategory insert(CraftCategory category) {
        category.validate();
        Instant now = Instant.now();
        category.setCreatedAt(now);
        category.setUpdatedAt(now);
        String sql = """
                INSERT INTO craft_categories (name, description, is_system, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """;
        long id = JdbcSupport.insertAndReturnId(tx, sql, ps -> {
            ps.setString(1, category.getName());
            ps.setString(2, category.getDescription());
            ps.setInt(3, category.isSystemCategory() ? 1 : 0);
            ps.setString(4, category.getStatus().name());
            ps.setString(5, now.toString());
            ps.setString(6, now.toString());
        }, "Failed to create craft category");
        category.setId(id);
        return category;
    }

    @Override
    public void update(CraftCategory category) {
        if (category.getId() == null) {
            throw new PersistenceException("Cannot update craft category without id.");
        }
        category.validate();
        Instant now = Instant.now();
        category.setUpdatedAt(now);
        String sql = """
                UPDATE craft_categories
                SET name = ?, description = ?, status = ?, updated_at = ?
                WHERE id = ?
                """;
        int updated = JdbcSupport.executeUpdate(tx, sql, ps -> {
            ps.setString(1, category.getName());
            ps.setString(2, category.getDescription());
            ps.setString(3, category.getStatus().name());
            ps.setString(4, now.toString());
            ps.setLong(5, category.getId());
        }, "Failed to update craft category");
        if (updated == 0) {
            throw new PersistenceException("Craft category not found with id=" + category.getId());
        }
    }

    @Override
    public void updateStatus(long categoryId, ArchivalStatus status) {
        int updated = JdbcSupport.executeUpdate(tx,
                "UPDATE craft_categories SET status = ?, updated_at = ? WHERE id = ?",
                ps -> {
                    ps.setString(1, status.name());
                    ps.setString(2, Instant.now().toString());
                    ps.setLong(3, categoryId);
                },
                "Failed to update craft category status");
        if (updated == 0) {
            throw new PersistenceException("Craft category not found with id=" + categoryId);
        }
    }

    @Override
    public Optional<CraftCategory> findById(Long id) {
        return JdbcSupport.queryOne(tx,
                "SELECT * FROM craft_categories WHERE id = ?",
                ps -> ps.setLong(1, id),
                SqliteCraftCategoryDao::mapRow);
    }

    @Override
    public Optional<CraftCategory> findByName(String name) {
        return JdbcSupport.queryOne(tx,
                "SELECT * FROM craft_categories WHERE name = ? COLLATE NOCASE",
                ps -> ps.setString(1, name == null ? "" : name.trim()),
                SqliteCraftCategoryDao::mapRow);
    }

    @Override
    public List<CraftCategory> findAll() {
        return JdbcSupport.queryList(tx,
                "SELECT * FROM craft_categories ORDER BY name COLLATE NOCASE ASC, id ASC",
                null,
                SqliteCraftCategoryDao::mapRow);
    }

    @Override
    public List<CraftCategory> findByStatus(ArchivalStatus status) {
        return JdbcSupport.queryList(tx,
                "SELECT * FROM craft_categories WHERE status = ? ORDER BY name COLLATE NOCASE ASC, id ASC",
                ps -> ps.setString(1, status.name()),
                SqliteCraftCategoryDao::mapRow);
    }

    static CraftCategory mapRow(ResultSet rs) throws SQLException {
        return new CraftCategory(
                rs.getLong("id"),
                rs.getString("name"),
                rs.getString("description"),
                rs.getInt("is_system") == 1,
                ArchivalStatus.valueOf(rs.getString("status")),
                JdbcSupport.getInstant(rs, "created_at"),
                JdbcSupport.getInstant(rs, "updated_at")
        );
    }
}
