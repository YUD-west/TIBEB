package com.tibeb.domain;

/**
 * Aggregate report row per registered product (#10).
 */
public record ProductReportRow(
        long productId,
        String productSku,
        String productName,
        String artisanName,
        String categoryName,
        ProductStatus status,
        String passportCode,
        IdentityStatus identityStatus,
        long recordedUnitsSold,
        MoneySantim recordedRevenue,
        long voidedCount
) {
}
