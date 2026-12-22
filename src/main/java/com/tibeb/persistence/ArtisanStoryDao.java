package com.tibeb.persistence;

import com.tibeb.domain.ArtisanStory;

import java.util.List;
import java.util.Optional;

/**
 * Persistence operations for artisan background, technique, and heritage stories.
 */
public interface ArtisanStoryDao extends Dao<ArtisanStory, Long> {

    ArtisanStory insert(ArtisanStory story);

    void update(ArtisanStory story);

    void deleteById(long storyId);

    List<ArtisanStory> findByArtisanId(long artisanId);

    List<ArtisanStory> findByProductId(long productId);

    /**
     * Deterministic latest story directly attached to productId (updated_at DESC, id DESC).
     */
    Optional<ArtisanStory> findLatestForProduct(long productId);

    /**
     * Deterministic latest general story for artisanId where product_id IS NULL (updated_at DESC, id DESC).
     */
    Optional<ArtisanStory> findLatestGeneralForArtisan(long artisanId);
}
