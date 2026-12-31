package com.tibeb.service;

import com.tibeb.service.MediaAssetRecord.MediaDomain;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Offline loader and deterministic category/region-aware selector for curated
 * Ethiopian craft, artisan-practice, cultural-origin, and heritage video assets.
 */
public final class MediaCatalogService {

    public static final String BUNDLED_MANIFEST_RESOURCE = "/media/media-manifest.json";

    private static final Logger LOG = LoggerFactory.getLogger(MediaCatalogService.class);
    private static final Set<String> GENERIC_CATEGORY_TOKENS = Set.of(
            "traditional", "ethiopian", "handmade", "craft", "crafts",
            "ceremonial", "custom", "other", "objects", "items", "art", "heritage"
    );

    private static volatile MediaCatalogService bundledInstance;

    private final List<MediaAssetRecord> items;

    private MediaCatalogService(List<MediaAssetRecord> items) {
        this.items = List.copyOf(items);
    }

    public static MediaCatalogService bundled() {
        MediaCatalogService cached = bundledInstance;
        if (cached != null) {
            return cached;
        }
        synchronized (MediaCatalogService.class) {
            if (bundledInstance == null) {
                bundledInstance = loadFromClasspath(BUNDLED_MANIFEST_RESOURCE);
            }
            return bundledInstance;
        }
    }

    public static MediaCatalogService loadFromClasspath(String manifestResourcePath) {
        if (manifestResourcePath == null || manifestResourcePath.isBlank()) {
            return new MediaCatalogService(List.of());
        }
        try (InputStream in = MediaCatalogService.class.getResourceAsStream(manifestResourcePath)) {
            if (in == null) {
                LOG.warn("Curated media manifest not found on classpath: {}", manifestResourcePath);
                return new MediaCatalogService(List.of());
            }
            String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            return fromJson(json, path -> MediaCatalogService.class.getResource(path) != null);
        } catch (IOException | RuntimeException ex) {
            LOG.warn("Failed reading curated media manifest {}: {}", manifestResourcePath, ex.getMessage());
            return new MediaCatalogService(List.of());
        }
    }

    public static MediaCatalogService fromJson(String json, Predicate<String> resourceExistsCheck) {
        Objects.requireNonNull(resourceExistsCheck, "resourceExistsCheck");
        if (json == null || json.isBlank()) {
            return new MediaCatalogService(List.of());
        }
        try {
            Map<String, Object> root = MinimalJson.parseObject(json);
            Object rawItems = root.get("items");
            if (!(rawItems instanceof List<?> list)) {
                return new MediaCatalogService(List.of());
            }
            List<MediaAssetRecord> parsed = new ArrayList<>();
            for (Object entry : list) {
                if (!(entry instanceof Map<?, ?> rawMap)) {
                    continue;
                }
                MediaAssetRecord rec = parseEntry(rawMap);
                if (rec != null && isAllowedResourcePath(rec.resourcePath())
                        && resourceExistsCheck.test(rec.resourcePath())) {
                    parsed.add(rec);
                } else if (rec != null) {
                    LOG.warn("Skipping missing or disallowed media asset path: {}", rec.resourcePath());
                }
            }
            parsed.sort(Comparator.comparing(MediaAssetRecord::id));
            return new MediaCatalogService(parsed);
        } catch (RuntimeException ex) {
            LOG.warn("Invalid curated media manifest JSON; falling back to vector artwork: {}", ex.getMessage());
            return new MediaCatalogService(List.of());
        }
    }

    public List<MediaAssetRecord> allItems() {
        return items;
    }

    public List<MediaAssetRecord> listByDomain(MediaDomain domain) {
        if (domain == null) {
            return List.of();
        }
        return items.stream().filter(i -> i.domain() == domain).toList();
    }

    /**
     * Selects a curated craft photo matching the category (with subtype preference at epoch 0
     * and full in-category rotation when refreshed), never falling back to unrelated categories.
     */
    public Optional<MediaAssetRecord> selectCraftMedia(String categoryName,
                                                       String productTitle,
                                                       String materialsOrOrigin,
                                                       String stableSeed,
                                                       int rotationOffset) {
        List<MediaAssetRecord> craftItems = listByDomain(MediaDomain.CRAFT);
        if (craftItems.isEmpty()) {
            return Optional.empty();
        }

        String normCat = normalize(categoryName);
        String combinedContext = normalize(joinNonBlank(productTitle, materialsOrOrigin));
        boolean coffeeContext = containsAnyKeyword(combinedContext,
                "coffee", "jebena", "bunna", "buna", "rekebot");

        List<MediaAssetRecord> categoryPool = new ArrayList<>();
        if (!normCat.isEmpty() && !"other".equals(normCat)) {
            for (MediaAssetRecord item : craftItems) {
                if (hasExactMatch(item.categoryMatches(), normCat)) {
                    categoryPool.add(item);
                }
            }
        }

        // For Pottery vs Coffee specialization, keep coffee products strictly inside coffee/jebena vessels
        if ("pottery".equals(normCat) && !categoryPool.isEmpty()) {
            if (coffeeContext) {
                List<MediaAssetRecord> coffeePottery = filterByKeywords(categoryPool,
                        "coffee", "jebena", "bunna");
                if (!coffeePottery.isEmpty()) {
                    categoryPool = coffeePottery;
                }
            } else {
                List<MediaAssetRecord> vesselPottery = categoryPool.stream()
                        .filter(i -> !normalize(i.craftCategory()).equals("coffee")
                                || containsAnyKeyword(normalize(i.fileName()), "jebena", "pots"))
                        .toList();
                if (!vesselPottery.isEmpty()) {
                    categoryPool = new ArrayList<>(vesselPottery);
                }
            }
        }

        // Preferred highest-scoring subtype subset within the valid category pool
        List<MediaAssetRecord> preferred = categoryPool;
        if (!categoryPool.isEmpty() && !combinedContext.isEmpty()) {
            int maxScore = 0;
            for (MediaAssetRecord item : categoryPool) {
                int s = overlapCount(item.keywords(), combinedContext);
                if (s > maxScore) {
                    maxScore = s;
                }
            }
            if (maxScore > 0) {
                int best = maxScore;
                List<MediaAssetRecord> subtype = categoryPool.stream()
                        .filter(i -> overlapCount(i.keywords(), combinedContext) == best)
                        .toList();
                if (!subtype.isEmpty()) {
                    preferred = subtype;
                }
            }
        }

        // For "Other" or custom categories, only match genuine craft keywords (never arbitrary photos)
        if (categoryPool.isEmpty()) {
            String searchText = "other".equals(normCat)
                    ? combinedContext
                    : normalize(joinNonBlank(categoryName, combinedContext));
            categoryPool.addAll(matchExplicitKeywords(craftItems, searchText));
            preferred = categoryPool;
        }

        return pickRotatingRing(categoryPool, preferred, stableSeed, rotationOffset);
    }

    /**
     * Selects an illustrative Ethiopian artisan-in-practice photo matching the craft specialty.
     * Returns empty for specialties without an authentic matching artisan process image.
     */
    public Optional<MediaAssetRecord> selectArtisanMedia(String craftSpecialty,
                                                         String region,
                                                         String stableSeed,
                                                         int rotationOffset) {
        String spec = normalize(craftSpecialty);
        if (spec.isEmpty()) {
            return Optional.empty();
        }
        List<MediaAssetRecord> pool = new ArrayList<>();
        for (MediaAssetRecord item : items) {
            boolean isPracticeAsset = item.domain() == MediaDomain.ARTISAN
                    || "craft-textiles-loom-01".equals(item.id())
                    || "craft-textiles-shemane".equals(item.id())
                    || "craft-coffee-laketana".equals(item.id())
                    || "craft-pottery-dorze-artisan".equals(item.id())
                    || "craft-pottery-sidama-dist".equals(item.id());
            if (isPracticeAsset && matchesTextTokens(item, spec)) {
                pool.add(item);
            }
        }
        return pickRotatingRing(pool, pool, stableSeed, rotationOffset);
    }

    /**
     * Selects a regional Ethiopian cultural-origin landscape matching the named origin or region.
     * Returns empty when no bundled origin photograph matches the geographic site/region.
     */
    public Optional<MediaAssetRecord> selectOriginMedia(String originName,
                                                        String region,
                                                        String stableSeed,
                                                        int rotationOffset) {
        List<MediaAssetRecord> originItems = listByDomain(MediaDomain.ORIGIN);
        if (originItems.isEmpty()) {
            return Optional.empty();
        }
        String nameNorm = normalize(originName);
        String regionNorm = normalize(region);
        if (nameNorm.isEmpty() && regionNorm.isEmpty()) {
            return Optional.empty();
        }

        List<MediaAssetRecord> exactTown = new ArrayList<>();
        String combined = normalize(joinNonBlank(originName, region));
        for (MediaAssetRecord item : originItems) {
            for (String kw : item.keywords()) {
                String k = normalize(kw);
                if (k.length() >= 4 && combined.contains(k) && !GENERIC_CATEGORY_TOKENS.contains(k)) {
                    exactTown.add(item);
                    break;
                }
            }
        }

        List<MediaAssetRecord> broadRegion = new ArrayList<>();
        for (MediaAssetRecord item : originItems) {
            for (String r : item.regionMatches()) {
                String rn = normalize(r);
                if (!rn.isEmpty() && (regionNorm.contains(rn) || nameNorm.contains(rn))) {
                    broadRegion.add(item);
                    break;
                }
            }
        }

        List<MediaAssetRecord> pool = !broadRegion.isEmpty() ? broadRegion : exactTown;
        List<MediaAssetRecord> preferred = !exactTown.isEmpty() ? exactTown : broadRegion;
        return pickRotatingRing(pool, preferred, stableSeed, rotationOffset);
    }

    /**
     * Selects a rotating highlight photo for Home welcome showcase or Admin cultural spotlight.
     */
    public Optional<MediaAssetRecord> selectSpotlight(String slotKey, int rotationOffset) {
        List<MediaAssetRecord> gallery = items.stream()
                .filter(i -> i.domain() == MediaDomain.CRAFT
                        || i.domain() == MediaDomain.ORIGIN
                        || i.domain() == MediaDomain.ARTISAN)
                .toList();
        return pickRotatingRing(gallery, gallery, slotKey, rotationOffset);
    }

    public Optional<MediaAssetRecord> findHeritageVideo() {
        List<MediaAssetRecord> videos = listByDomain(MediaDomain.VIDEO);
        for (MediaAssetRecord v : videos) {
            if ("video-heritage-background".equals(v.id())) {
                return Optional.of(v);
            }
        }
        return videos.stream().findFirst();
    }

    /**
     * Selects a bundled offline craft-process film matching the specified category
     * (for example, Gamo wood-carving film for Wood Carving), falling back to the primary heritage film.
     */
    public Optional<MediaAssetRecord> selectVideoForCategory(String categoryName) {
        String normCat = normalize(categoryName);
        if (!normCat.isEmpty()) {
            List<MediaAssetRecord> videos = listByDomain(MediaDomain.VIDEO);
            for (MediaAssetRecord v : videos) {
                if (!"video-heritage-background".equals(v.id())
                        && (hasExactMatch(v.categoryMatches(), normCat)
                        || normalize(v.craftCategory()).equals(normCat))) {
                    return Optional.of(v);
                }
            }
        }
        return findHeritageVideo();
    }

    private static List<MediaAssetRecord> matchExplicitKeywords(List<MediaAssetRecord> craftItems, String text) {
        if (text.isEmpty()) {
            return List.of();
        }
        List<String> tokens = extractMeaningfulTokens(text);
        if (tokens.isEmpty()) {
            return List.of();
        }
        List<MediaAssetRecord> hits = new ArrayList<>();
        for (MediaAssetRecord item : craftItems) {
            for (String tok : tokens) {
                boolean matchedKw = item.keywords().stream()
                        .map(MediaCatalogService::normalize)
                        .anyMatch(kw -> kw.equals(tok) || (tok.length() >= 5 && kw.contains(tok)));
                boolean matchedCat = item.categoryMatches().stream()
                        .map(MediaCatalogService::normalize)
                        .anyMatch(cm -> cm.equals(tok) || (tok.length() >= 5 && cm.contains(tok)));
                if (matchedKw || matchedCat) {
                    hits.add(item);
                    break;
                }
            }
        }
        return hits;
    }

    private static boolean matchesTextTokens(MediaAssetRecord item, String text) {
        List<String> tokens = extractMeaningfulTokens(text);
        if (tokens.isEmpty()) {
            return false;
        }
        Set<String> itemTerms = new LinkedHashSet<>();
        item.keywords().forEach(k -> itemTerms.add(normalize(k)));
        item.categoryMatches().forEach(c -> {
            itemTerms.add(normalize(c));
            extractMeaningfulTokens(normalize(c)).forEach(itemTerms::add);
        });
        for (String tok : tokens) {
            if (itemTerms.contains(tok)) {
                return true;
            }
            for (String term : itemTerms) {
                if (tok.length() >= 4 && term.length() >= 4
                        && (term.startsWith(tok) || tok.startsWith(term))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static List<MediaAssetRecord> filterByKeywords(List<MediaAssetRecord> source, String... kws) {
        List<MediaAssetRecord> out = new ArrayList<>();
        for (MediaAssetRecord item : source) {
            for (String kw : kws) {
                if (item.keywords().stream().anyMatch(k -> normalize(k).contains(kw))) {
                    out.add(item);
                    break;
                }
            }
        }
        return out;
    }

    private static int overlapCount(List<String> keywords, String normalizedContext) {
        int score = 0;
        for (String kw : keywords) {
            String k = normalize(kw);
            if (k.length() >= 4 && normalizedContext.contains(k)) {
                score++;
            }
        }
        return score;
    }

    private static boolean hasExactMatch(List<String> candidates, String normTarget) {
        for (String c : candidates) {
            if (normalize(c).equals(normTarget)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsAnyKeyword(String normalizedText, String... needles) {
        if (normalizedText.isEmpty()) {
            return false;
        }
        for (String needle : needles) {
            if (normalizedText.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private static List<String> extractMeaningfulTokens(String normalized) {
        if (normalized.isEmpty()) {
            return List.of();
        }
        String[] raw = normalized.split("[^a-z0-9]+");
        List<String> out = new ArrayList<>();
        for (String t : raw) {
            if (t.length() >= 3 && !GENERIC_CATEGORY_TOKENS.contains(t)) {
                out.add(t);
            }
        }
        return out;
    }

    /**
     * Selects deterministically across the full valid pool:
     * epoch 0 picks the hashed anchor from {@code preferred}; incrementing epoch rotates through
     * every distinct asset in {@code pool} in deterministic order so refresh controls always cycle visibly.
     */
    private static Optional<MediaAssetRecord> pickRotatingRing(List<MediaAssetRecord> pool,
                                                             List<MediaAssetRecord> preferred,
                                                             String stableSeed,
                                                             int rotationOffset) {
        if (pool == null || pool.isEmpty()) {
            return Optional.empty();
        }
        List<MediaAssetRecord> sortedPool = pool.stream()
                .distinct()
                .sorted(Comparator.comparing(MediaAssetRecord::id))
                .toList();
        List<MediaAssetRecord> sortedPref = (preferred == null || preferred.isEmpty())
                ? sortedPool
                : preferred.stream().distinct().sorted(Comparator.comparing(MediaAssetRecord::id)).toList();

        int hash = fnv1aHash(stableSeed == null ? "tibeb" : stableSeed);
        MediaAssetRecord anchor = sortedPref.get(Math.floorMod(hash, sortedPref.size()));

        List<MediaAssetRecord> ring = new ArrayList<>(sortedPool.size());
        ring.add(anchor);
        int anchorPoolIdx = sortedPool.indexOf(anchor);
        int start = anchorPoolIdx >= 0 ? anchorPoolIdx : Math.floorMod(hash, sortedPool.size());
        for (int i = 1; i < sortedPool.size(); i++) {
            MediaAssetRecord next = sortedPool.get(Math.floorMod(start + i, sortedPool.size()));
            if (!next.equals(anchor)) {
                ring.add(next);
            }
        }
        return Optional.of(ring.get(Math.floorMod(rotationOffset, ring.size())));
    }

    private static int fnv1aHash(String text) {
        int hash = 0x811c9dc5;
        for (int i = 0; i < text.length(); i++) {
            hash ^= text.charAt(i);
            hash *= 0x01000193;
        }
        return hash;
    }

    private static boolean isAllowedResourcePath(String path) {
        if (path == null || path.isBlank() || path.contains("..") || path.contains("\\")) {
            return false;
        }
        return path.startsWith("/media/") || path.startsWith("/videos/");
    }

    private static MediaAssetRecord parseEntry(Map<?, ?> m) {
        String id = str(m.get("id"));
        String fileName = str(m.get("fileName"));
        String resourcePath = str(m.get("resourcePath"));
        String mediaType = str(m.get("mediaType"));
        String domainRaw = str(m.get("domain")).toUpperCase(Locale.ROOT);
        if (id.isEmpty() || resourcePath.isEmpty() || domainRaw.isEmpty()) {
            return null;
        }
        MediaDomain domain;
        try {
            domain = MediaDomain.valueOf(domainRaw);
        } catch (IllegalArgumentException ex) {
            return null;
        }
        String license = str(m.get("license"));
        String licenseUrl = str(m.get("licenseUrl"));
        if (licenseUrl.isEmpty()) {
            licenseUrl = defaultLicenseUrl(license);
        }
        String modifications = str(m.get("modifications"));
        if (modifications.isEmpty()) {
            modifications = domain == MediaDomain.VIDEO
                    ? "Original owner-supplied MP4 reel (unmodified)"
                    : "Downscaled to max 900px JPEG for offline desktop archive";
        }
        return new MediaAssetRecord(
                id,
                fileName,
                resourcePath,
                mediaType,
                domain,
                str(m.get("craftCategory")),
                strList(m.get("categoryMatches")),
                strList(m.get("regionMatches")),
                strList(m.get("keywords")),
                str(m.get("description")),
                str(m.get("sourceUrl")),
                str(m.get("creator")),
                license,
                licenseUrl,
                modifications,
                Boolean.TRUE.equals(m.get("attributionRequired")),
                str(m.get("attribution"))
        );
    }

    private static String defaultLicenseUrl(String license) {
        return switch (license) {
            case "CC BY 2.0" -> "https://creativecommons.org/licenses/by/2.0/";
            case "CC BY 4.0" -> "https://creativecommons.org/licenses/by/4.0/";
            case "CC BY-SA 2.0" -> "https://creativecommons.org/licenses/by-sa/2.0/";
            case "CC BY-SA 3.0" -> "https://creativecommons.org/licenses/by-sa/3.0/";
            case "CC BY-SA 4.0" -> "https://creativecommons.org/licenses/by-sa/4.0/";
            case "CC0" -> "https://creativecommons.org/publicdomain/zero/1.0/";
            case "Public domain" -> "https://creativecommons.org/publicdomain/mark/1.0/";
            default -> "";
        };
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }

    private static List<String> strList(Object o) {
        if (!(o instanceof List<?> list)) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (Object e : list) {
            String s = str(e);
            if (!s.isEmpty()) {
                out.add(s);
            }
        }
        return List.copyOf(out);
    }

    private static String joinNonBlank(String a, String b) {
        String sa = a == null ? "" : a.trim();
        String sb = b == null ? "" : b.trim();
        if (sa.isEmpty()) return sb;
        if (sb.isEmpty()) return sa;
        return sa + " " + sb;
    }

    private static String normalize(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }
}
