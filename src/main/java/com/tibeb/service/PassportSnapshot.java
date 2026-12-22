package com.tibeb.service;

import com.tibeb.domain.ProductPassportView;

import java.util.Objects;

/**
 * Immutable input projection used to format a deterministic 9-line offline QR passport payload.
 */
public record PassportSnapshot(
        String passportCode,
        String productName,
        String artisanFullName,
        String artisanTownOrCommunity,
        String artisanRegion,
        String originName,
        String originRegion,
        String craftCategoryName,
        String materials,
        String storySummary
) {

    public static PassportSnapshot fromView(ProductPassportView view, String passportCode, String storySummary) {
        Objects.requireNonNull(view, "view");
        return new PassportSnapshot(
                passportCode,
                view.product().getName(),
                view.artisan().getFullName(),
                view.artisan().getTownOrCommunity(),
                view.artisan().getRegion(),
                view.craftOrigin().getOriginName(),
                view.craftOrigin().getRegion(),
                view.craftCategory().getName(),
                view.product().getMaterials(),
                storySummary
        );
    }
}
