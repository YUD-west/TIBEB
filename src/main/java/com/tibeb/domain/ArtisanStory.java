package com.tibeb.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * Narrative describing an artisan's background, skills, techniques, or heritage traditions.
 */
public class ArtisanStory extends BaseEntity {

    private Long artisanId;
    private Long productId; // optional
    private String title;
    private StoryType storyType;
    private String narrative;

    public ArtisanStory() {
        this.title = "";
        this.storyType = StoryType.HERITAGE;
        this.narrative = "";
    }

    public ArtisanStory(Long id, Long artisanId, Long productId, String title,
                        StoryType storyType, String narrative,
                        Instant createdAt, Instant updatedAt) {
        super(id, createdAt, updatedAt);
        this.artisanId = artisanId;
        this.productId = productId;
        this.title = safeTrim(title);
        this.storyType = storyType != null ? storyType : StoryType.HERITAGE;
        this.narrative = safeTrim(narrative);
    }

    public Long getArtisanId() {
        return artisanId;
    }

    public void setArtisanId(Long artisanId) {
        this.artisanId = Objects.requireNonNull(artisanId, "artisanId");
    }

    public Long getProductId() {
        return productId;
    }

    public void setProductId(Long productId) {
        this.productId = productId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = requireNonBlank(title, "Story title");
    }

    public StoryType getStoryType() {
        return storyType;
    }

    public void setStoryType(StoryType storyType) {
        this.storyType = Objects.requireNonNull(storyType, "storyType");
    }

    public String getNarrative() {
        return narrative;
    }

    public void setNarrative(String narrative) {
        this.narrative = requireNonBlank(narrative, "Story narrative");
    }

    @Override
    public void validate() {
        if (artisanId == null || artisanId <= 0) {
            throw new ValidationException("Artisan is required for a story.");
        }
        requireNonBlank(title, "Story title");
        if (storyType == null) {
            throw new ValidationException("Story type is required.");
        }
        requireNonBlank(narrative, "Story narrative");
    }
}
