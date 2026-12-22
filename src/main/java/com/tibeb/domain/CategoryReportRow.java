package com.tibeb.domain;

/**
 * Aggregate report row per craft category (#10).
 */
public record CategoryReportRow(
        long categoryId,
        String categoryName,
        ArchivalStatus status,
        long originCount,
        long productCount,
        long recordedSalesCount,
        MoneySantim recordedTotalAmount
) {
}
