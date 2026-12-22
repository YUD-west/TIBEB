package com.tibeb.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * Regional craft origin and cultural heritage profile linked to a controlled CraftCategory.
 */
public class CraftOrigin extends BaseEntity implements Archivable {

    private String originName;
    private String region;
    private Long craftCategoryId;
    private String craftCategoryName;
    private String culturalBackground;
    private String traditionalTechniques;
    private ArchivalStatus status;

    public CraftOrigin() {
        this.originName = "";
        this.region = "";
        this.craftCategoryName = "";
        this.culturalBackground = "";
        this.traditionalTechniques = "";
        this.status = ArchivalStatus.ACTIVE;
    }

    public CraftOrigin(Long id, String originName, String region, Long craftCategoryId,
                       String craftCategoryName, String culturalBackground,
                       String traditionalTechniques, ArchivalStatus status,
                       Instant createdAt, Instant updatedAt) {
        super(id, createdAt, updatedAt);
        this.originName = safeTrim(originName);
        this.region = safeTrim(region);
        this.craftCategoryId = craftCategoryId;
        this.craftCategoryName = safeTrim(craftCategoryName);
        this.culturalBackground = safeTrim(culturalBackground);
        this.traditionalTechniques = safeTrim(traditionalTechniques);
        this.status = status != null ? status : ArchivalStatus.ACTIVE;
    }

    public String getOriginName() {
        return originName;
    }

    public void setOriginName(String originName) {
        this.originName = requireNonBlank(originName, "Origin name");
    }

    public String getRegion() {
        return region;
    }

    public void setRegion(String region) {
        this.region = requireNonBlank(region, "Region");
    }

    public Long getCraftCategoryId() {
        return craftCategoryId;
    }

    public void setCraftCategoryId(Long craftCategoryId) {
        this.craftCategoryId = Objects.requireNonNull(craftCategoryId, "craftCategoryId");
    }

    public String getCraftCategoryName() {
        return craftCategoryName;
    }

    public void setCraftCategoryName(String craftCategoryName) {
        this.craftCategoryName = safeTrim(craftCategoryName);
    }

    public String getCulturalBackground() {
        return culturalBackground;
    }

    public void setCulturalBackground(String culturalBackground) {
        this.culturalBackground = requireNonBlank(culturalBackground, "Cultural background");
    }

    public String getTraditionalTechniques() {
        return traditionalTechniques;
    }

    public void setTraditionalTechniques(String traditionalTechniques) {
        this.traditionalTechniques = safeTrim(traditionalTechniques);
    }

    @Override
    public ArchivalStatus getStatus() {
        return status;
    }

    public void setStatus(ArchivalStatus status) {
        this.status = Objects.requireNonNull(status, "status");
    }

    @Override
    public void validate() {
        requireNonBlank(originName, "Origin name");
        requireNonBlank(region, "Region");
        if (craftCategoryId == null || craftCategoryId <= 0) {
            throw new ValidationException("Craft category is required.");
        }
        requireNonBlank(culturalBackground, "Cultural background");
        if (status == null) {
            throw new ValidationException("Craft origin status is required.");
        }
    }

    @Override
    public String toString() {
        return originName + ", " + region
                + (craftCategoryName.isEmpty() ? "" : " [" + craftCategoryName + "]");
    }
}
