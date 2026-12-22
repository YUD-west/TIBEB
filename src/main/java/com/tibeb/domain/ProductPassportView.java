package com.tibeb.domain;

import java.util.List;

/**
 * Complete joined product passport projection for Functionality #7 (Product Story Access).
 */
public record ProductPassportView(
        Product product,
        Artisan artisan,
        CraftOrigin craftOrigin,
        CraftCategory craftCategory,
        DigitalIdentity digitalIdentity,
        List<ArtisanStory> stories
) {
    public ProductPassportView {
        stories = stories == null ? List.of() : List.copyOf(stories);
    }
}
