package com.tibeb.persistence;

import com.tibeb.domain.ArchivalStatus;
import com.tibeb.domain.Artisan;

import java.util.List;
import java.util.Optional;

/**
 * Persistence operations for Ethiopian artisan profiles.
 */
public interface ArtisanDao extends Dao<Artisan, Long> {

    Artisan insert(Artisan artisan);

    void update(Artisan artisan);

    void updateStatus(long artisanId, ArchivalStatus status);

    void deleteById(long artisanId);

    Optional<Artisan> findByCode(String artisanCode);

    List<Artisan> findByStatus(ArchivalStatus status);

    List<Artisan> findPotentialDuplicates(String fullName, String region);
}
