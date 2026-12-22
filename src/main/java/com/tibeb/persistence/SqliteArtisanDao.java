package com.tibeb.persistence;

import com.tibeb.domain.ArchivalStatus;
import com.tibeb.domain.Artisan;
import com.tibeb.domain.PersistenceException;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * SQLite JDBC implementation of ArtisanDao.
 */
public class SqliteArtisanDao implements ArtisanDao {

    private final TransactionManager tx;

    public SqliteArtisanDao(TransactionManager tx) {
        this.tx = tx;
    }

    @Override
    public Artisan insert(Artisan artisan) {
        artisan.validate();
        Instant now = Instant.now();
        artisan.setCreatedAt(now);
        artisan.setUpdatedAt(now);
        String sql = """
                INSERT INTO artisans (
                    artisan_code, full_name, region, town_or_community, craft_specialty,
                    years_experience, background_bio, contact_info, status, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        long id = JdbcSupport.insertAndReturnId(tx, sql, ps -> {
            ps.setString(1, artisan.getArtisanCode());
            ps.setString(2, artisan.getFullName());
            ps.setString(3, artisan.getRegion());
            ps.setString(4, artisan.getTownOrCommunity());
            ps.setString(5, artisan.getCraftSpecialty());
            ps.setInt(6, artisan.getYearsExperience());
            ps.setString(7, artisan.getBackgroundBio());
            ps.setString(8, artisan.getContactInfo());
            ps.setString(9, artisan.getStatus().name());
            ps.setString(10, now.toString());
            ps.setString(11, now.toString());
        }, "Failed to register artisan");
        artisan.setId(id);
        return artisan;
    }

    @Override
    public void update(Artisan artisan) {
        if (artisan.getId() == null) {
            throw new PersistenceException("Cannot update artisan without id.");
        }
        artisan.validate();
        Instant now = Instant.now();
        artisan.setUpdatedAt(now);
        String sql = """
                UPDATE artisans SET
                    artisan_code = ?, full_name = ?, region = ?, town_or_community = ?,
                    craft_specialty = ?, years_experience = ?, background_bio = ?,
                    contact_info = ?, status = ?, updated_at = ?
                WHERE id = ?
                """;
        int updated = JdbcSupport.executeUpdate(tx, sql, ps -> {
            ps.setString(1, artisan.getArtisanCode());
            ps.setString(2, artisan.getFullName());
            ps.setString(3, artisan.getRegion());
            ps.setString(4, artisan.getTownOrCommunity());
            ps.setString(5, artisan.getCraftSpecialty());
            ps.setInt(6, artisan.getYearsExperience());
            ps.setString(7, artisan.getBackgroundBio());
            ps.setString(8, artisan.getContactInfo());
            ps.setString(9, artisan.getStatus().name());
            ps.setString(10, now.toString());
            ps.setLong(11, artisan.getId());
        }, "Failed to update artisan");
        if (updated == 0) {
            throw new PersistenceException("Artisan not found with id=" + artisan.getId());
        }
    }

    @Override
    public void updateStatus(long artisanId, ArchivalStatus status) {
        String sql = "UPDATE artisans SET status = ?, updated_at = ? WHERE id = ?";
        int updated = JdbcSupport.executeUpdate(tx, sql, ps -> {
            ps.setString(1, status.name());
            ps.setString(2, Instant.now().toString());
            ps.setLong(3, artisanId);
        }, "Failed to update artisan status");
        if (updated == 0) {
            throw new PersistenceException("Artisan not found with id=" + artisanId);
        }
    }

    @Override
    public void deleteById(long artisanId) {
        int deleted = JdbcSupport.executeUpdate(tx,
                "DELETE FROM artisans WHERE id = ?",
                ps -> ps.setLong(1, artisanId),
                "Failed to delete artisan");
        if (deleted == 0) {
            throw new PersistenceException("Artisan not found with id=" + artisanId);
        }
    }

    @Override
    public Optional<Artisan> findById(Long id) {
        return JdbcSupport.queryOne(tx,
                "SELECT * FROM artisans WHERE id = ?",
                ps -> ps.setLong(1, id),
                SqliteArtisanDao::mapRow);
    }

    @Override
    public Optional<Artisan> findByCode(String artisanCode) {
        return JdbcSupport.queryOne(tx,
                "SELECT * FROM artisans WHERE artisan_code = ? COLLATE NOCASE",
                ps -> ps.setString(1, artisanCode == null ? "" : artisanCode.trim()),
                SqliteArtisanDao::mapRow);
    }

    @Override
    public List<Artisan> findAll() {
        return JdbcSupport.queryList(tx,
                "SELECT * FROM artisans ORDER BY full_name COLLATE NOCASE ASC, id ASC",
                null,
                SqliteArtisanDao::mapRow);
    }

    @Override
    public List<Artisan> findByStatus(ArchivalStatus status) {
        return JdbcSupport.queryList(tx,
                "SELECT * FROM artisans WHERE status = ? ORDER BY full_name COLLATE NOCASE ASC, id ASC",
                ps -> ps.setString(1, status.name()),
                SqliteArtisanDao::mapRow);
    }

    @Override
    public List<Artisan> findPotentialDuplicates(String fullName, String region) {
        String nameVal = fullName == null ? "" : fullName.trim();
        String regionVal = region == null ? "" : region.trim();
        String sql = """
                SELECT * FROM artisans
                WHERE lower(trim(full_name)) = lower(?)
                  AND (? = '' OR lower(trim(region)) = lower(?))
                ORDER BY id ASC
                """;
        return JdbcSupport.queryList(tx, sql, ps -> {
            ps.setString(1, nameVal);
            ps.setString(2, regionVal);
            ps.setString(3, regionVal);
        }, SqliteArtisanDao::mapRow);
    }

    static Artisan mapRow(ResultSet rs) throws SQLException {
        return new Artisan(
                rs.getLong("id"),
                rs.getString("artisan_code"),
                rs.getString("full_name"),
                rs.getString("region"),
                rs.getString("town_or_community"),
                rs.getString("craft_specialty"),
                rs.getInt("years_experience"),
                rs.getString("background_bio"),
                rs.getString("contact_info"),
                ArchivalStatus.valueOf(rs.getString("status")),
                JdbcSupport.getInstant(rs, "created_at"),
                JdbcSupport.getInstant(rs, "updated_at")
        );
    }
}
