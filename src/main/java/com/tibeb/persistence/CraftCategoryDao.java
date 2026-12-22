package com.tibeb.persistence;

import com.tibeb.domain.ArchivalStatus;
import com.tibeb.domain.CraftCategory;

import java.util.List;
import java.util.Optional;

/**
 * Persistence operations for controlled craft categories.
 */
public interface CraftCategoryDao extends Dao<CraftCategory, Long> {

    CraftCategory insert(CraftCategory category);

    void update(CraftCategory category);

    void updateStatus(long categoryId, ArchivalStatus status);

    Optional<CraftCategory> findByName(String name);

    List<CraftCategory> findByStatus(ArchivalStatus status);
}
