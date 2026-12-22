package com.tibeb.persistence;

import com.tibeb.domain.ArchivalStatus;
import com.tibeb.domain.CraftOrigin;

import java.util.List;

/**
 * Persistence operations for regional craft origins and cultural heritage records.
 */
public interface CraftOriginDao extends Dao<CraftOrigin, Long> {

    CraftOrigin insert(CraftOrigin origin);

    void update(CraftOrigin origin);

    void updateStatus(long originId, ArchivalStatus status);

    void deleteById(long originId);

    List<CraftOrigin> findByStatus(ArchivalStatus status);

    /**
     * Returns ACTIVE craft origins whose parent craft category is also ACTIVE.
     */
    List<CraftOrigin> findActiveSelectable();
}
