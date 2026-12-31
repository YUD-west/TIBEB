package com.tibeb.ui;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Discovers and caches offline MP4 background video assets under src/main/resources/videos/
 * into a local file URI readable by JavaFX MediaPlayer without compressed-JAR seeking issues.
 */
public final class HomeVideoCatalog {

    private static final String[] RESOURCE_FOLDERS = {
            "cultural-heritage",
            "crafts/woodwork",
            "crafts/pottery",
            "landscapes",
            "artisans",
            "national-identity"
    };

    private static final String PREFERRED_1080 = "/videos/cultural-heritage/tibeb-bg-1080.mp4";
    private static final String FALLBACK_720 = "/videos/cultural-heritage/tibeb-bg-720.mp4";

    private HomeVideoCatalog() {
    }

    public static Optional<String> resolveVideoUri(String resourcePath) {
        if (resourcePath == null || resourcePath.isBlank()) {
            return resolvePrimaryVideoUri();
        }
        String clean = resourcePath.trim();
        if (!clean.startsWith("/videos/") || clean.contains("..") || clean.contains("\\")
                || !isSupportedVideoFileName(clean)) {
            return Optional.empty();
        }
        String relUnderVideos = clean.substring("/videos/".length());
        for (Path root : List.of(Path.of("src", "main", "resources", "videos"), Path.of("videos"))) {
            Path localCandidate = root.resolve(relUnderVideos);
            if (Files.isRegularFile(localCandidate)) {
                return Optional.of(localCandidate.toUri().toASCIIString());
            }
        }
        String fileName = Path.of(relUnderVideos).getFileName().toString();
        return extractClasspathVideo(clean, fileName).map(p -> p.toUri().toASCIIString());
    }

    public static Optional<String> resolvePrimaryVideoUri() {
        List<Path> localFiles = discoverExternalVideoFiles();
        for (String name : List.of("tibeb-bg-1080.mp4", "tibeb-bg-720.mp4")) {
            for (Path p : localFiles) {
                if (p.getFileName().toString().equalsIgnoreCase(name)) {
                    return Optional.of(p.toUri().toASCIIString());
                }
            }
        }
        Optional<Path> cached1080 = extractClasspathVideo(PREFERRED_1080, "tibeb-bg-1080.mp4");
        if (cached1080.isPresent()) {
            return Optional.of(cached1080.get().toUri().toASCIIString());
        }
        Optional<Path> cached720 = extractClasspathVideo(FALLBACK_720, "tibeb-bg-720.mp4");
        if (cached720.isPresent()) {
            return Optional.of(cached720.get().toUri().toASCIIString());
        }
        if (!localFiles.isEmpty()) {
            return Optional.of(localFiles.get(0).toUri().toASCIIString());
        }
        return Optional.empty();
    }

    static List<String> listSupportedCategories() {
        return List.of(RESOURCE_FOLDERS);
    }

    static boolean isSupportedVideoFileName(String name) {
        if (name == null) {
            return false;
        }
        String lower = name.trim().toLowerCase(Locale.ROOT);
        return lower.endsWith(".mp4");
    }

    private static List<Path> discoverExternalVideoFiles() {
        List<Path> results = new ArrayList<>();
        Path devVideosRoot = Path.of("src", "main", "resources", "videos");
        Path appVideosRoot = Path.of("videos");
        for (Path root : List.of(devVideosRoot, appVideosRoot)) {
            if (!Files.isDirectory(root)) {
                continue;
            }
            for (String sub : RESOURCE_FOLDERS) {
                Path dir = root.resolve(sub);
                if (!Files.isDirectory(dir)) {
                    continue;
                }
                try (Stream<Path> walk = Files.list(dir)) {
                    walk.filter(Files::isRegularFile)
                            .filter(p -> isSupportedVideoFileName(p.getFileName().toString()))
                            .sorted(Comparator.comparing(p -> p.getFileName().toString()))
                            .forEach(results::add);
                } catch (IOException ignored) {
                    // Fallback to classpath resource extraction.
                }
            }
        }
        return results;
    }

    private static Optional<Path> extractClasspathVideo(String resourcePath, String fileName) {
        try (InputStream in = HomeVideoCatalog.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                return Optional.empty();
            }
            Path cacheDir = resolveCacheDirectory();
            Files.createDirectories(cacheDir);
            Path target = cacheDir.resolve(fileName);

            long expectedSize = readContentLengthIfAvailable(resourcePath);
            if (Files.isRegularFile(target) && Files.size(target) > 0
                    && (expectedSize < 0 || Files.size(target) == expectedSize)) {
                return Optional.of(target);
            }

            Path temp = Files.createTempFile(cacheDir, fileName + ".", ".tmp");
            try {
                Files.copy(in, temp, StandardCopyOption.REPLACE_EXISTING);
                try {
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (IOException ex) {
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temp);
            }
            return Optional.of(target);
        } catch (IOException ex) {
            return Optional.empty();
        }
    }

    private static long readContentLengthIfAvailable(String resourcePath) {
        try (InputStream in = HomeVideoCatalog.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                return -1L;
            }
            // Only rely on exact File size if local FileInputStream; otherwise extract cleanly if missing.
            return -1L;
        } catch (IOException ex) {
            return -1L;
        }
    }

    private static Path resolveCacheDirectory() {
        String localAppData = System.getenv("LOCALAPPDATA");
        if (localAppData != null && !localAppData.isBlank()) {
            return Path.of(localAppData, "TIBEB", "cache", "videos");
        }
        return Path.of(System.getProperty("java.io.tmpdir"), "tibeb-video-cache");
    }
}
