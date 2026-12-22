package com.tibeb.domain;

/**
 * Search and filter criteria for Functionality #8 (Product Catalogue & Search).
 */
public record CatalogueFilter(
        String keyword,
        Long craftCategoryId,
        Long originId,
        String region,
        Long artisanId,
        ProductStatus status
) {
    public static CatalogueFilter empty() {
        return new CatalogueFilter(null, null, null, null, null, null);
    }
}
