package com.tibeb.domain;

import java.time.Instant;

/**
 * Abstract base entity representing a named person in TIBEB (Artisan or Administrator).
 */
public abstract class Person extends BaseEntity {

    private String fullName;
    private String contactInfo;

    protected Person() {
        this.fullName = "";
        this.contactInfo = "";
    }

    protected Person(Long id, String fullName, String contactInfo, Instant createdAt, Instant updatedAt) {
        super(id, createdAt, updatedAt);
        this.fullName = safeTrim(fullName);
        this.contactInfo = safeTrim(contactInfo);
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = requireNonBlank(fullName, "Full name");
    }

    public String getContactInfo() {
        return contactInfo;
    }

    public void setContactInfo(String contactInfo) {
        this.contactInfo = safeTrim(contactInfo);
    }

    protected void validatePersonFields() {
        requireNonBlank(fullName, "Full name");
    }
}
