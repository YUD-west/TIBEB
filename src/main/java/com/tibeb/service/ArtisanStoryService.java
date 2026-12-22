package com.tibeb.service;

import com.tibeb.domain.ArtisanStory;
import com.tibeb.domain.Product;
import com.tibeb.domain.ValidationException;
import com.tibeb.persistence.ArtisanDao;
import com.tibeb.persistence.ArtisanStoryDao;
import com.tibeb.persistence.ProductDao;

import java.util.List;
import java.util.Objects;

/**
 * Admin-enforced service managing Artisan Craft Stories (#4), preserving duplicate story titles
 * and strict Option A artisan ownership when linked to a product.
 */
public class ArtisanStoryService {

    private final ArtisanStoryDao artisanStoryDao;
    private final ArtisanDao artisanDao;
    private final ProductDao productDao;
    private final AuthService authService;

    public ArtisanStoryService(ArtisanStoryDao artisanStoryDao,
                               ArtisanDao artisanDao,
                               ProductDao productDao,
                               AuthService authService) {
        this.artisanStoryDao = Objects.requireNonNull(artisanStoryDao, "artisanStoryDao");
        this.artisanDao = Objects.requireNonNull(artisanDao, "artisanDao");
        this.productDao = Objects.requireNonNull(productDao, "productDao");
        this.authService = Objects.requireNonNull(authService, "authService");
    }

    public ArtisanStory createStory(ArtisanStory story) {
        authService.requireAuthenticatedAdmin();
        Objects.requireNonNull(story, "story");
        validateOwnershipAndIds(story);
        story.validate();
        return artisanStoryDao.insert(story);
    }

    public ArtisanStory updateStory(ArtisanStory story) {
        authService.requireAuthenticatedAdmin();
        Objects.requireNonNull(story, "story");
        long validId = ValidationSupport.requirePositiveId(story.getId(), "Story ID");
        artisanStoryDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Artisan story not found with id=" + validId));
        validateOwnershipAndIds(story);
        story.validate();
        artisanStoryDao.update(story);
        return artisanStoryDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Artisan story not found with id=" + validId));
    }

    public void deleteStory(long storyId) {
        authService.requireAuthenticatedAdmin();
        long validId = ValidationSupport.requirePositiveId(storyId, "Story ID");
        artisanStoryDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Artisan story not found with id=" + validId));
        artisanStoryDao.deleteById(validId);
    }

    public List<ArtisanStory> findByArtisanId(long artisanId) {
        authService.requireAuthenticatedAdmin();
        long validId = ValidationSupport.requirePositiveId(artisanId, "Artisan ID");
        return artisanStoryDao.findByArtisanId(validId);
    }

    public List<ArtisanStory> findByProductId(long productId) {
        authService.requireAuthenticatedAdmin();
        long validId = ValidationSupport.requirePositiveId(productId, "Product ID");
        return artisanStoryDao.findByProductId(validId);
    }

    private void validateOwnershipAndIds(ArtisanStory story) {
        long artisanId = ValidationSupport.requirePositiveId(story.getArtisanId(), "Artisan ID");
        artisanDao.findById(artisanId)
                .orElseThrow(() -> new ValidationException("Artisan not found with id=" + artisanId));
        if (story.getProductId() != null) {
            long productId = ValidationSupport.requirePositiveId(story.getProductId(), "Product ID");
            Product product = productDao.findById(productId)
                    .orElseThrow(() -> new ValidationException("Product not found with id=" + productId));
            if (!product.getArtisanId().equals(artisanId)) {
                throw new ValidationException(
                        "Product-linked story must belong to the product's registered artisan.");
            }
        }
    }
}
