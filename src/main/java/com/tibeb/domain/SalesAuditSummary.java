package com.tibeb.domain;

/**
 * Aggregate sales and voided-audit summary for #10 Administrative Reports.
 */
public record SalesAuditSummary(
        long recordedCount,
        long recordedUnits,
        MoneySantim recordedTotalAmount,
        MoneySantim recordedArtisanEarnings,
        long voidedCount,
        long voidedUnits,
        MoneySantim voidedTotalAmount
) {
}
