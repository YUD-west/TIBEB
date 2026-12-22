package com.tibeb.service;

import com.tibeb.domain.ArchivalStatus;
import com.tibeb.domain.CraftCategory;
import com.tibeb.domain.DuplicateOrConflictException;
import com.tibeb.domain.ValidationException;
import com.tibeb.persistence.CraftCategoryDao;

import java.util.List;
import java.util.Objects;

/**
 * Admin-enforced service for controlled Craft Category administration (#3, #10).
 */
public class CraftCategoryService {

    private final CraftCategoryDao craftCategoryDao;
    private final AuthService authService;

    public CraftCategoryService(CraftCategoryDao craftCategoryDao, AuthService authService) {
        this.craftCategoryDao = Objects.requireNonNull(craftCategoryDao, "craftCategoryDao");
        this.authService = Objects.requireNonNull(authService, "authService");
    }

    public CraftCategory addCategory(String name, String description) {
        authService.requireAuthenticatedAdmin();
        String trimmedName = ValidationSupport.requireNonBlank(name, "Craft category name");
        if (craftCategoryDao.findByName(trimmedName).isPresent()) {
            throw new DuplicateOrConflictException("Craft category already exists: " + trimmedName);
        }
        CraftCategory category = new CraftCategory(
                null,
                trimmedName,
                ValidationSupport.safeTrim(description),
                false,
                ArchivalStatus.ACTIVE,
                null,
                null);
        category.validate();
        return craftCategoryDao.insert(category);
    }

    public CraftCategory renameCategory(long categoryId, String newName, String newDescription) {
        authService.requireAuthenticatedAdmin();
        long validId = ValidationSupport.requirePositiveId(categoryId, "Craft category ID");
        String trimmedName = ValidationSupport.requireNonBlank(newName, "Craft category name");

        CraftCategory existing = craftCategoryDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Craft category not found with id=" + validId));

        craftCategoryDao.findByName(trimmedName)
                .filter(other -> !other.getId().equals(validId))
                .ifPresent(other -> {
                    throw new DuplicateOrConflictException("Craft category already exists: " + trimmedName);
                });

        existing.setName(trimmedName);
        existing.setDescription(ValidationSupport.safeTrim(newDescription));
        existing.validate();
        craftCategoryDao.update(existing);
        return craftCategoryDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Craft category not found with id=" + validId));
    }

    public CraftCategory archiveCategory(long categoryId) {
        return updateStatus(categoryId, ArchivalStatus.ARCHIVED);
    }

    public CraftCategory reactivateCategory(long categoryId) {
        return updateStatus(categoryId, ArchivalStatus.ACTIVE);
    }

    public List<CraftCategory> findAll() {
        authService.requireAuthenticatedAdmin();
        return craftCategoryDao.findAll();
    }

    public List<CraftCategory> findByStatus(ArchivalStatus status) {
        authService.requireAuthenticatedAdmin();
        Objects.requireNonNull(status, "status");
        return craftCategoryDao.findByStatus(status);
    }

    private CraftCategory updateStatus(long categoryId, ArchivalStatus status) {
        authService.requireAuthenticatedAdmin();
        long validId = ValidationSupport.requirePositiveId(categoryId, "Craft category ID");
        craftCategoryDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Craft category not found with id=" + validId));
        craftCategoryDao.updateStatus(validId, status);
        return craftCategoryDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Craft category not found with id=" + validId));
    }
}
