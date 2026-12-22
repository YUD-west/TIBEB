package com.tibeb.domain;

/**
 * Joined catalog item projection for browsing and searching products.
 */
public record CatalogueItemView(
        long productId,
        String productSku,
        String productName,
        String materials,
        MoneySantim unitPrice,
        ProductStatus productStatus,
        long artisanId,
        String artisanCode,
        String artisanName,
        String artisanRegion,
        long originId,
        String originName,
        String originRegion,
        long craftCategoryId,
        String craftCategoryName,
        String passportCode,
        IdentityStatus identityStatus
) {
}
