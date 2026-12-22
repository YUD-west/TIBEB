package com.tibeb.persistence;

import com.tibeb.domain.CatalogueFilter;
import com.tibeb.domain.CatalogueItemView;

import java.util.List;

/**
 * Read-only query interface for Functionality #8 (Product Catalogue & Search).
 */
public interface CatalogueQueryDao {

    List<CatalogueItemView> search(CatalogueFilter filter);
}
