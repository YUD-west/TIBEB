package com.tibeb.service;

import com.tibeb.domain.ArchivalStatus;
import com.tibeb.domain.Artisan;
import com.tibeb.domain.ValidationException;
import com.tibeb.persistence.ArtisanDao;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Admin-enforced service for Ethiopian Artisan registration and lifecycle management (#1).
 */
public class ArtisanService {

    private static final String CODE_PREFIX = "ART";

    private final ArtisanDao artisanDao;
    private final AuthService authService;
    private final Clock clock;

    public ArtisanService(ArtisanDao artisanDao, AuthService authService) {
        this(artisanDao, authService, Clock.systemDefaultZone());
    }

    ArtisanService(ArtisanDao artisanDao, AuthService authService, Clock clock) {
        this.artisanDao = Objects.requireNonNull(artisanDao, "artisanDao");
        this.authService = Objects.requireNonNull(authService, "authService");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public String suggestNextArtisanCode() {
        authService.requireAuthenticatedAdmin();
        int year = LocalDate.now(clock).getYear();
        List<String> existingCodes = artisanDao.findAll().stream()
                .map(Artisan::getArtisanCode)
                .toList();
        return CodeGenerationSupport.suggestNextCode(CODE_PREFIX, year, existingCodes);
    }

    public Artisan registerArtisan(Artisan artisan) {
        authService.requireAuthenticatedAdmin();
        Objects.requireNonNull(artisan, "artisan");

        int year = LocalDate.now(clock).getYear();
        String suppliedCode = artisan.getArtisanCode();
        return CodeGenerationSupport.insertWithCollisionRetry(
                suppliedCode,
                CODE_PREFIX,
                year,
                () -> artisanDao.findAll().stream().map(Artisan::getArtisanCode).toList(),
                code -> artisanDao.findByCode(code).isPresent(),
                code -> {
                    Artisan copy = new Artisan(
                            null, code, artisan.getFullName(), artisan.getRegion(),
                            artisan.getTownOrCommunity(), artisan.getCraftSpecialty(),
                            artisan.getYearsExperience(), artisan.getBackgroundBio(),
                            artisan.getContactInfo(),
                            artisan.getStatus() != null ? artisan.getStatus() : ArchivalStatus.ACTIVE,
                            null, null);
                    copy.validate();
                    return artisanDao.insert(copy);
                });
    }

    public Artisan updateArtisan(Artisan artisan) {
        authService.requireAuthenticatedAdmin();
        Objects.requireNonNull(artisan, "artisan");
        long validId = ValidationSupport.requirePositiveId(artisan.getId(), "Artisan ID");
        artisanDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Artisan not found with id=" + validId));
        artisan.validate();
        artisanDao.update(artisan);
        return artisanDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Artisan not found with id=" + validId));
    }

    public Artisan archiveArtisan(long artisanId) {
        return updateStatus(artisanId, ArchivalStatus.ARCHIVED);
    }

    public Artisan reactivateArtisan(long artisanId) {
        return updateStatus(artisanId, ArchivalStatus.ACTIVE);
    }

    public void deleteArtisan(long artisanId) {
        authService.requireAuthenticatedAdmin();
        long validId = ValidationSupport.requirePositiveId(artisanId, "Artisan ID");
        artisanDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Artisan not found with id=" + validId));
        artisanDao.deleteById(validId);
    }

    public List<Artisan> findPotentialDuplicates(String fullName, String region) {
        authService.requireAuthenticatedAdmin();
        String name = ValidationSupport.requireNonBlank(fullName, "Full name");
        String reg = ValidationSupport.safeTrim(region);
        return artisanDao.findPotentialDuplicates(name, reg);
    }

    public Optional<Artisan> findById(long artisanId) {
        authService.requireAuthenticatedAdmin();
        long validId = ValidationSupport.requirePositiveId(artisanId, "Artisan ID");
        return artisanDao.findById(validId);
    }

    public List<Artisan> findAll() {
        authService.requireAuthenticatedAdmin();
        return artisanDao.findAll();
    }

    public List<Artisan> findByStatus(ArchivalStatus status) {
        authService.requireAuthenticatedAdmin();
        Objects.requireNonNull(status, "status");
        return artisanDao.findByStatus(status);
    }

    private Artisan updateStatus(long artisanId, ArchivalStatus status) {
        authService.requireAuthenticatedAdmin();
        long validId = ValidationSupport.requirePositiveId(artisanId, "Artisan ID");
        artisanDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Artisan not found with id=" + validId));
        artisanDao.updateStatus(validId, status);
        return artisanDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Artisan not found with id=" + validId));
    }
}
