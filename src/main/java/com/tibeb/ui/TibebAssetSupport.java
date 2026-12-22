package com.tibeb.ui;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Safe classpath resource loader for optional license-verified UI design assets
 * placed under src/main/resources/assets/ (requiring attribution in /assets/LICENSES.txt).
 */
public final class TibebAssetSupport {

    private static final String LICENSE_MANIFEST = "/assets/LICENSES.txt";

    private TibebAssetSupport() {
    }

    public static Optional<BufferedImage> loadLicensedImage(String resourceFileName) {
        if (resourceFileName == null || resourceFileName.isBlank()
                || resourceFileName.contains("..") || resourceFileName.contains("/")) {
            return Optional.empty();
        }
        String cleanName = resourceFileName.trim();
        if (!isAssetListedInLicenseManifest(cleanName)) {
            return Optional.empty();
        }
        try (InputStream in = TibebAssetSupport.class.getResourceAsStream("/assets/" + cleanName)) {
            if (in == null) {
                return Optional.empty();
            }
            return Optional.ofNullable(ImageIO.read(in));
        } catch (IOException ex) {
            return Optional.empty();
        }
    }

    private static boolean isAssetListedInLicenseManifest(String cleanName) {
        try (InputStream in = TibebAssetSupport.class.getResourceAsStream(LICENSE_MANIFEST)) {
            if (in == null) {
                return false;
            }
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            return text.lines()
                    .map(String::trim)
                    .anyMatch(line -> !line.isEmpty() && !line.startsWith("#") && line.contains(cleanName));
        } catch (IOException ex) {
            return false;
        }
    }
}
