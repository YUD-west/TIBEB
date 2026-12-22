package com.tibeb.service;

import com.tibeb.domain.ArchivalStatus;
import com.tibeb.domain.Artisan;
import com.tibeb.domain.CatalogueFilter;
import com.tibeb.domain.CatalogueItemView;
import com.tibeb.domain.CraftCategory;
import com.tibeb.domain.CraftOrigin;
import com.tibeb.persistence.ArtisanDao;
import com.tibeb.persistence.CatalogueQueryDao;
import com.tibeb.persistence.CraftCategoryDao;
import com.tibeb.persistence.CraftOriginDao;

import java.util.List;
import java.util.Objects;

/**
 * Visitor- and Admin-accessible read-only catalogue search and filter lookup service (#8).
 */
public class CatalogueService {

    private final CatalogueQueryDao catalogueQueryDao;
    private final CraftCategoryDao craftCategoryDao;
    private final CraftOriginDao craftOriginDao;
    private final ArtisanDao artisanDao;

    public CatalogueService(CatalogueQueryDao catalogueQueryDao,
                            CraftCategoryDao craftCategoryDao,
                            CraftOriginDao craftOriginDao,
                            ArtisanDao artisanDao) {
        this.catalogueQueryDao = Objects.requireNonNull(catalogueQueryDao, "catalogueQueryDao");
        this.craftCategoryDao = Objects.requireNonNull(craftCategoryDao, "craftCategoryDao");
        this.craftOriginDao = Objects.requireNonNull(craftOriginDao, "craftOriginDao");
        this.artisanDao = Objects.requireNonNull(artisanDao, "artisanDao");
    }

    public List<CatalogueItemView> search(CatalogueFilter filter) {
        CatalogueFilter normalized = filter == null ? CatalogueFilter.empty() : filter;
        if (normalized.craftCategoryId() != null) {
            ValidationSupport.requirePositiveId(normalized.craftCategoryId(), "Craft category ID");
        }
        if (normalized.originId() != null) {
            ValidationSupport.requirePositiveId(normalized.originId(), "Craft origin ID");
        }
        if (normalized.artisanId() != null) {
            ValidationSupport.requirePositiveId(normalized.artisanId(), "Artisan ID");
        }
        return catalogueQueryDao.search(normalized);
    }

    public List<CraftCategory> listActiveCategories() {
        return craftCategoryDao.findByStatus(ArchivalStatus.ACTIVE);
    }

    public List<CraftOrigin> listSelectableOrigins() {
        return craftOriginDao.findActiveSelectable();
    }

    public List<Artisan> listActiveArtisans() {
        return artisanDao.findByStatus(ArchivalStatus.ACTIVE);
    }
}
