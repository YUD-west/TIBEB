package com.tibeb.domain;

/**
 * Aggregate report row per registered artisan (#10).
 */
public record ArtisanReportRow(
        long artisanId,
        String artisanCode,
        String fullName,
        String region,
        String craftSpecialty,
        ArchivalStatus status,
        long productCount,
        long storyCount,
        long recordedSalesCount,
        MoneySantim recordedArtisanEarnings
) {
}
