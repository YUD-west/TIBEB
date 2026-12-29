package com.tibeb.service;

import java.util.List;

/**
 * Immutable metadata record for a verified locally bundled photograph or video in
 * {@code /media/media-manifest.json}.
 */
public record MediaAssetRecord(
        String id,
        String fileName,
        String resourcePath,
        String mediaType,
        MediaDomain domain,
        String craftCategory,
        List<String> categoryMatches,
        List<String> regionMatches,
        List<String> keywords,
        String description,
        String sourceUrl,
        String creator,
        String license,
        String licenseUrl,
        String modifications,
        boolean attributionRequired,
        String attribution
) {

    public enum MediaDomain {
        CRAFT,
        ARTISAN,
        ORIGIN,
        VIDEO
    }
}
