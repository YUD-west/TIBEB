package com.tibeb.service;

import com.tibeb.domain.ArchivalStatus;
import com.tibeb.domain.CraftCategory;
import com.tibeb.domain.CraftOrigin;
import com.tibeb.domain.DuplicateOrConflictException;
import com.tibeb.domain.ValidationException;
import com.tibeb.persistence.CraftCategoryDao;
import com.tibeb.persistence.CraftOriginDao;

import java.util.List;
import java.util.Objects;

/**
 * Admin-enforced service for regional Craft Origins and Cultural Information (#3).
 */
public class CraftOriginService {

    private final CraftOriginDao craftOriginDao;
    private final CraftCategoryDao craftCategoryDao;
    private final AuthService authService;

    public CraftOriginService(CraftOriginDao craftOriginDao,
                              CraftCategoryDao craftCategoryDao,
                              AuthService authService) {
        this.craftOriginDao = Objects.requireNonNull(craftOriginDao, "craftOriginDao");
        this.craftCategoryDao = Objects.requireNonNull(craftCategoryDao, "craftCategoryDao");
        this.authService = Objects.requireNonNull(authService, "authService");
    }

    public CraftOrigin createOrigin(CraftOrigin origin) {
        authService.requireAuthenticatedAdmin();
        Objects.requireNonNull(origin, "origin");
        long categoryId = ValidationSupport.requirePositiveId(origin.getCraftCategoryId(), "Craft category ID");
        requireActiveCategory(categoryId);
        origin.validate();
        return craftOriginDao.insert(origin);
    }

    public CraftOrigin updateOrigin(CraftOrigin origin) {
        authService.requireAuthenticatedAdmin();
        Objects.requireNonNull(origin, "origin");
        long validId = ValidationSupport.requirePositiveId(origin.getId(), "Craft origin ID");
        long categoryId = ValidationSupport.requirePositiveId(origin.getCraftCategoryId(), "Craft category ID");

        CraftOrigin existing = craftOriginDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Craft origin not found with id=" + validId));
        boolean categoryChanged = !existing.getCraftCategoryId().equals(categoryId);
        boolean reactivating = existing.getStatus() == ArchivalStatus.ARCHIVED
                && origin.getStatus() == ArchivalStatus.ACTIVE;
        if (categoryChanged || reactivating) {
            requireActiveCategory(categoryId);
        }
        origin.validate();
        craftOriginDao.update(origin);
        return craftOriginDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Craft origin not found with id=" + validId));
    }

    public CraftOrigin archiveOrigin(long originId) {
        authService.requireAuthenticatedAdmin();
        long validId = ValidationSupport.requirePositiveId(originId, "Craft origin ID");
        craftOriginDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Craft origin not found with id=" + validId));
        craftOriginDao.updateStatus(validId, ArchivalStatus.ARCHIVED);
        return craftOriginDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Craft origin not found with id=" + validId));
    }

    public CraftOrigin reactivateOrigin(long originId) {
        authService.requireAuthenticatedAdmin();
        long validId = ValidationSupport.requirePositiveId(originId, "Craft origin ID");
        CraftOrigin existing = craftOriginDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Craft origin not found with id=" + validId));
        requireActiveCategory(existing.getCraftCategoryId());
        craftOriginDao.updateStatus(validId, ArchivalStatus.ACTIVE);
        return craftOriginDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Craft origin not found with id=" + validId));
    }

    public void deleteOrigin(long originId) {
        authService.requireAuthenticatedAdmin();
        long validId = ValidationSupport.requirePositiveId(originId, "Craft origin ID");
        craftOriginDao.findById(validId)
                .orElseThrow(() -> new ValidationException("Craft origin not found with id=" + validId));
        craftOriginDao.deleteById(validId);
    }

    public List<CraftOrigin> findAll() {
        authService.requireAuthenticatedAdmin();
        return craftOriginDao.findAll();
    }

    public List<CraftOrigin> findActiveSelectable() {
        authService.requireAuthenticatedAdmin();
        return craftOriginDao.findActiveSelectable();
    }

    private void requireActiveCategory(long categoryId) {
        CraftCategory category = craftCategoryDao.findById(categoryId)
                .orElseThrow(() -> new ValidationException("Craft category not found with id=" + categoryId));
        if (!category.isActive()) {
            throw new DuplicateOrConflictException(
                    "Cannot link or activate craft origin under an ARCHIVED craft category: " + category.getName());
        }
    }
}
