package com.tibeb.persistence;

import java.util.List;
import java.util.Optional;

/**
 * Base persistence contract for primary domain entities.
 */
public interface Dao<T, ID> {

    Optional<T> findById(ID id);

    List<T> findAll();
}
