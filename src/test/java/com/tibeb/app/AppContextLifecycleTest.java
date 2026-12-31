package com.tibeb.app;

import com.tibeb.ui.TibebAssetSupport;
import com.tibeb.ui.TibebBrandIcon;
import com.tibeb.ui.TibebTheme;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class AppContextLifecycleTest {

    @TempDir
    Path tempDir;

    @Test
    void appContextWiresOfflineDatabaseServicesAndEnforcesStrictLayerBoundaries() throws Exception {
        Path dataDir = tempDir.resolve("tibeb-data");
        try (AppContext ctx = AppContext.open(dataDir)) {
            assertTrue(Files.exists(dataDir.resolve("tibeb.db")));
            assertTrue(Files.isDirectory(dataDir.resolve("backups")));
            assertFalse(ctx.authService().hasAnyAdministrator());
            assertTrue(ctx.authService().getCurrentAdmin().isEmpty());

            // Visitor read-only services work immediately with seeded taxonomy
            assertEquals(9, ctx.catalogueService().listActiveCategories().size());
            assertTrue(ctx.catalogueService().search(null).isEmpty());
            assertTrue(ctx.productStoryAccessService().findByPassportCode("TIBEB-2026-000001").isEmpty());

            assertNotNull(ctx.artisanService());
            assertNotNull(ctx.craftCategoryService());
            assertNotNull(ctx.craftOriginService());
            assertNotNull(ctx.productService());
            assertNotNull(ctx.artisanStoryService());
            assertNotNull(ctx.digitalIdentityService());
            assertNotNull(ctx.qrCodeService());
            assertNotNull(ctx.salesService());
            assertNotNull(ctx.reportService());
            assertNotNull(ctx.backupService());
        }

        // Visual system & multi-resolution official logo ICO export
        TibebTheme.install();
        assertNotNull(AppContextLifecycleTest.class.getResource("/assets/tibeb-mark.png"),
                "Missing bundled official mark /assets/tibeb-mark.png");
        assertNotNull(AppContextLifecycleTest.class.getResource("/assets/tibeb-logo.png"),
                "Missing bundled official full logo /assets/tibeb-logo.png");
        BufferedImage officialMark64 = TibebBrandIcon.renderImage(64);
        assertEquals(0, (officialMark64.getRGB(0, 0) >>> 24), "Official emblem must keep transparent outer corners");
        int centerRgb = officialMark64.getRGB(32, 32);
        assertTrue(((centerRgb >> 16) & 0xFF) > 150 && ((centerRgb >> 8) & 0xFF) > 120,
                "Center of official TIBEB emblem must retain gold diamond motif");
        List<BufferedImage> icons = TibebBrandIcon.renderWindowIcons();
        assertEquals(4, icons.size());
        Path icoFile = tempDir.resolve("tibeb.ico");
        TibebBrandIcon.exportWindowsIco(icoFile);
        byte[] icoBytes = Files.readAllBytes(icoFile);
        assertTrue(icoBytes.length > 200);
        assertEquals(0, icoBytes[0]);
        assertEquals(0, icoBytes[1]);
        assertEquals(1, icoBytes[2]);
        assertEquals(0, icoBytes[3]);
        assertTrue(TibebAssetSupport.loadLicensedImage("unverified-external.png").isEmpty());

        // Bundled offline landing assets (JavaFX stylesheet, SIL OFL fonts, MP4 fallback check, and LICENSES.txt)
        assertNotNull(AppContextLifecycleTest.class.getResource("/com/tibeb/ui/fx/tibeb.css"),
                "Missing JavaFX stylesheet /com/tibeb/ui/fx/tibeb.css");
        assertFalse(javafx.application.Application.class.isAssignableFrom(Main.class),
                "Main entry point must not extend javafx.application.Application for classpath & jpackage compatibility");
        assertNotNull(AppContextLifecycleTest.class.getResource("/assets/LICENSES.txt"));
        assertNotNull(AppContextLifecycleTest.class.getResource("/videos/cultural-heritage/tibeb-bg-1080.mp4"),
                "Missing bundled offline homepage video tibeb-bg-1080.mp4");
        for (String font : List.of(
                "CormorantGaramond-SemiBold.ttf",
                "CormorantGaramond-SemiBoldItalic.ttf",
                "HankenGrotesk-Regular.ttf",
                "HankenGrotesk-Medium.ttf",
                "HankenGrotesk-SemiBold.ttf",
                "NotoSansEthiopic-Bold.ttf")) {
            assertNotNull(AppContextLifecycleTest.class.getResource("/com/tibeb/ui/fonts/" + font),
                    "Missing bundled landing font: " + font);
        }

        // Strict static boundary check: com.tibeb.ui must NOT import persistence, JDBC/SQL, or networking
        Path uiDir = Path.of("src/main/java/com/tibeb/ui");
        assertTrue(Files.isDirectory(uiDir));
        try (Stream<Path> walk = Files.walk(uiDir)) {
            List<Path> uiFiles = walk.filter(p -> p.toString().endsWith(".java")).toList();
            assertFalse(uiFiles.isEmpty());
            for (Path f : uiFiles) {
                String src = Files.readString(f);
                assertFalse(src.contains("com.tibeb.persistence"), "UI must not depend on persistence: " + f);
                assertFalse(src.contains("java.sql."), "UI must not depend on java.sql: " + f);
                assertFalse(src.contains("java.net."), "UI must remain 100% offline: " + f);
            }
        }
    }
}
