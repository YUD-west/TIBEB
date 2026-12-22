package com.tibeb.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * Abstract root entity encapsulating persistence identifier, audit timestamps, and validation contract.
 */
public abstract class BaseEntity {

    private Long id;
    private Instant createdAt;
    private Instant updatedAt;

    protected BaseEntity() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    protected BaseEntity(Long id, Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.createdAt = createdAt != null ? createdAt : Instant.now();
        this.updatedAt = updatedAt != null ? updatedAt : this.createdAt;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    }

    /**
     * Validates all domain invariants for this entity.
     *
     * @throws ValidationException if any invariant fails
     */
    public abstract void validate();

    protected static String requireNonBlank(String value, String fieldLabel) {
        if (value == null || value.trim().isEmpty()) {
            throw new ValidationException(fieldLabel + " is required.");
        }
        return value.trim();
    }

    protected static String safeTrim(String value) {
        return value == null ? "" : value.trim();
    }
}
