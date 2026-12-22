package com.tibeb.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * Controlled traditional Ethiopian craft category taxonomy entry.
 */
public class CraftCategory extends BaseEntity implements Archivable {

    private String name;
    private String description;
    private boolean systemCategory;
    private ArchivalStatus status;

    public CraftCategory() {
        this.name = "";
        this.description = "";
        this.systemCategory = false;
        this.status = ArchivalStatus.ACTIVE;
    }

    public CraftCategory(Long id, String name, String description, boolean systemCategory,
                         ArchivalStatus status, Instant createdAt, Instant updatedAt) {
        super(id, createdAt, updatedAt);
        this.name = safeTrim(name);
        this.description = safeTrim(description);
        this.systemCategory = systemCategory;
        this.status = status != null ? status : ArchivalStatus.ACTIVE;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = requireNonBlank(name, "Craft category name");
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = safeTrim(description);
    }

    public boolean isSystemCategory() {
        return systemCategory;
    }

    public void setSystemCategory(boolean systemCategory) {
        this.systemCategory = systemCategory;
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
        requireNonBlank(name, "Craft category name");
        if (status == null) {
            throw new ValidationException("Craft category status is required.");
        }
    }

    @Override
    public String toString() {
        return name;
    }
}
