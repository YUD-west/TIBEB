package com.tibeb.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * Ethiopian artisan profile and craft specialty record.
 */
public class Artisan extends Person implements Identifiable, Archivable {

    private String artisanCode;
    private String region;
    private String townOrCommunity;
    private String craftSpecialty;
    private int yearsExperience;
    private String backgroundBio;
    private ArchivalStatus status;

    public Artisan() {
        this.artisanCode = "";
        this.region = "";
        this.townOrCommunity = "";
        this.craftSpecialty = "";
        this.yearsExperience = 0;
        this.backgroundBio = "";
        this.status = ArchivalStatus.ACTIVE;
    }

    public Artisan(Long id, String artisanCode, String fullName, String region,
                   String townOrCommunity, String craftSpecialty, int yearsExperience,
                   String backgroundBio, String contactInfo, ArchivalStatus status,
                   Instant createdAt, Instant updatedAt) {
        super(id, fullName, contactInfo, createdAt, updatedAt);
        this.artisanCode = safeTrim(artisanCode);
        this.region = safeTrim(region);
        this.townOrCommunity = safeTrim(townOrCommunity);
        this.craftSpecialty = safeTrim(craftSpecialty);
        this.yearsExperience = yearsExperience;
        this.backgroundBio = safeTrim(backgroundBio);
        this.status = status != null ? status : ArchivalStatus.ACTIVE;
    }

    public String getArtisanCode() {
        return artisanCode;
    }

    public void setArtisanCode(String artisanCode) {
        this.artisanCode = requireNonBlank(artisanCode, "Artisan code");
    }

    public String getRegion() {
        return region;
    }

    public void setRegion(String region) {
        this.region = requireNonBlank(region, "Region");
    }

    public String getTownOrCommunity() {
        return townOrCommunity;
    }

    public void setTownOrCommunity(String townOrCommunity) {
        this.townOrCommunity = safeTrim(townOrCommunity);
    }

    public String getCraftSpecialty() {
        return craftSpecialty;
    }

    public void setCraftSpecialty(String craftSpecialty) {
        this.craftSpecialty = requireNonBlank(craftSpecialty, "Craft specialty");
    }

    public int getYearsExperience() {
        return yearsExperience;
    }

    public void setYearsExperience(int yearsExperience) {
        if (yearsExperience < 0 || yearsExperience > 100) {
            throw new ValidationException("Years of experience must be between 0 and 100.");
        }
        this.yearsExperience = yearsExperience;
    }

    public String getBackgroundBio() {
        return backgroundBio;
    }

    public void setBackgroundBio(String backgroundBio) {
        this.backgroundBio = safeTrim(backgroundBio);
    }

    @Override
    public ArchivalStatus getStatus() {
        return status;
    }

    public void setStatus(ArchivalStatus status) {
        this.status = Objects.requireNonNull(status, "status");
    }

    @Override
    public String getIdentityCode() {
        return artisanCode;
    }

    @Override
    public String getDisplayLabel() {
        String loc = townOrCommunity.isEmpty() ? region : townOrCommunity + ", " + region;
        return getFullName() + " (" + artisanCode + " — " + loc + ")";
    }

    @Override
    public void validate() {
        validatePersonFields();
        requireNonBlank(artisanCode, "Artisan code");
        requireNonBlank(region, "Region");
        requireNonBlank(craftSpecialty, "Craft specialty");
        if (yearsExperience < 0 || yearsExperience > 100) {
            throw new ValidationException("Years of experience must be between 0 and 100.");
        }
        if (status == null) {
            throw new ValidationException("Artisan status is required.");
        }
    }
}
