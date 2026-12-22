package com.tibeb.persistence;

import com.tibeb.domain.ArtisanStory;
import com.tibeb.domain.PersistenceException;
import com.tibeb.domain.StoryType;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * SQLite JDBC implementation of ArtisanStoryDao.
 */
public class SqliteArtisanStoryDao implements ArtisanStoryDao {

    private final TransactionManager tx;

    public SqliteArtisanStoryDao(TransactionManager tx) {
        this.tx = tx;
    }

    @Override
    public ArtisanStory insert(ArtisanStory story) {
        story.validate();
        Instant now = Instant.now();
        story.setCreatedAt(now);
        story.setUpdatedAt(now);
        String sql = """
                INSERT INTO artisan_stories (
                    artisan_id, product_id, title, story_type, narrative, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                """;
        long id = JdbcSupport.insertAndReturnId(tx, sql, ps -> {
            ps.setLong(1, story.getArtisanId());
            JdbcSupport.setNullableLong(ps, 2, story.getProductId());
            ps.setString(3, story.getTitle());
            ps.setString(4, story.getStoryType().name());
            ps.setString(5, story.getNarrative());
            ps.setString(6, now.toString());
            ps.setString(7, now.toString());
        }, "Failed to save artisan story");
        story.setId(id);
        return story;
    }

    @Override
    public void update(ArtisanStory story) {
        if (story.getId() == null) {
            throw new PersistenceException("Cannot update artisan story without id.");
        }
        story.validate();
        Instant now = Instant.now();
        story.setUpdatedAt(now);
        String sql = """
                UPDATE artisan_stories SET
                    artisan_id = ?, product_id = ?, title = ?, story_type = ?,
                    narrative = ?, updated_at = ?
                WHERE id = ?
                """;
        int updated = JdbcSupport.executeUpdate(tx, sql, ps -> {
            ps.setLong(1, story.getArtisanId());
            JdbcSupport.setNullableLong(ps, 2, story.getProductId());
            ps.setString(3, story.getTitle());
            ps.setString(4, story.getStoryType().name());
            ps.setString(5, story.getNarrative());
            ps.setString(6, now.toString());
            ps.setLong(7, story.getId());
        }, "Failed to update artisan story");
        if (updated == 0) {
            throw new PersistenceException("Artisan story not found with id=" + story.getId());
        }
    }

    @Override
    public void deleteById(long storyId) {
        int deleted = JdbcSupport.executeUpdate(tx,
                "DELETE FROM artisan_stories WHERE id = ?",
                ps -> ps.setLong(1, storyId),
                "Failed to delete artisan story");
        if (deleted == 0) {
            throw new PersistenceException("Artisan story not found with id=" + storyId);
        }
    }

    @Override
    public Optional<ArtisanStory> findById(Long id) {
        return JdbcSupport.queryOne(tx,
                "SELECT * FROM artisan_stories WHERE id = ?",
                ps -> ps.setLong(1, id),
                SqliteArtisanStoryDao::mapRow);
    }

    @Override
    public List<ArtisanStory> findAll() {
        return JdbcSupport.queryList(tx,
                "SELECT * FROM artisan_stories ORDER BY updated_at DESC, id DESC",
                null,
                SqliteArtisanStoryDao::mapRow);
    }

    @Override
    public List<ArtisanStory> findByArtisanId(long artisanId) {
        return JdbcSupport.queryList(tx,
                "SELECT * FROM artisan_stories WHERE artisan_id = ? ORDER BY updated_at DESC, id DESC",
                ps -> ps.setLong(1, artisanId),
                SqliteArtisanStoryDao::mapRow);
    }

    @Override
    public List<ArtisanStory> findByProductId(long productId) {
        return JdbcSupport.queryList(tx,
                "SELECT * FROM artisan_stories WHERE product_id = ? ORDER BY updated_at DESC, id DESC",
                ps -> ps.setLong(1, productId),
                SqliteArtisanStoryDao::mapRow);
    }

    @Override
    public Optional<ArtisanStory> findLatestForProduct(long productId) {
        return JdbcSupport.queryOne(tx,
                "SELECT * FROM artisan_stories WHERE product_id = ? ORDER BY updated_at DESC, id DESC LIMIT 1",
                ps -> ps.setLong(1, productId),
                SqliteArtisanStoryDao::mapRow);
    }

    @Override
    public Optional<ArtisanStory> findLatestGeneralForArtisan(long artisanId) {
        return JdbcSupport.queryOne(tx,
                "SELECT * FROM artisan_stories WHERE artisan_id = ? AND product_id IS NULL ORDER BY updated_at DESC, id DESC LIMIT 1",
                ps -> ps.setLong(1, artisanId),
                SqliteArtisanStoryDao::mapRow);
    }

    static ArtisanStory mapRow(ResultSet rs) throws SQLException {
        return new ArtisanStory(
                rs.getLong("id"),
                rs.getLong("artisan_id"),
                JdbcSupport.getNullableLong(rs, "product_id"),
                rs.getString("title"),
                StoryType.valueOf(rs.getString("story_type")),
                rs.getString("narrative"),
                JdbcSupport.getInstant(rs, "created_at"),
                JdbcSupport.getInstant(rs, "updated_at")
        );
    }
}
