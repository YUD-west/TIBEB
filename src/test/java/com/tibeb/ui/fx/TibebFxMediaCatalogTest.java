package com.tibeb.ui.fx;

import com.tibeb.service.MediaAssetRecord;
import com.tibeb.service.MediaAssetRecord.MediaDomain;
import com.tibeb.service.MediaCatalogService;
import com.tibeb.ui.HomeVideoCatalog;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies offline Ethiopian craft media manifest integrity, open-license attribution,
 * strict category/origin/artisan matching, deterministic selection with rotation refresh,
 * missing/corrupt fallback resilience, and async JavaFX image decoding.
 */
class TibebFxMediaCatalogTest {

    @Test
    void manifestAssetsExistDecodeCleanlyAndPreserveLicensing() {
        MediaCatalogService catalog = MediaCatalogService.bundled();
        assertFalse(catalog.allItems().isEmpty(), "Bundled media manifest must load");

        long photos = catalog.listByDomain(MediaDomain.CRAFT).size()
                + catalog.listByDomain(MediaDomain.ARTISAN).size()
                + catalog.listByDomain(MediaDomain.ORIGIN).size();
        assertEquals(30, photos, "Expected 30 verified open-license Ethiopian photographs");
        assertEquals(1, catalog.listByDomain(MediaDomain.VIDEO).size(), "Expected heritage film manifest entry");

        for (MediaAssetRecord rec : catalog.allItems()) {
            assertNotNull(TibebFxMediaCatalogTest.class.getResource(rec.resourcePath()),
                    "Missing classpath resource for manifest item " + rec.id() + ": " + rec.resourcePath());
            assertFalse(rec.creator().isBlank(), "Missing creator for " + rec.id());
            assertFalse(rec.license().isBlank(), "Missing license for " + rec.id());
            if (rec.domain() != MediaDomain.VIDEO) {
                assertFalse(rec.licenseUrl().isBlank(), "Missing Creative Commons/PD licenseUrl for " + rec.id());
                assertFalse(rec.modifications().isBlank(), "Missing modification notice for " + rec.id());
            }
            assertFalse(rec.sourceUrl().isBlank(), "Missing sourceUrl for " + rec.id());
            assertFalse(rec.attribution().isBlank(), "Missing attribution for " + rec.id());

            if (rec.domain() != MediaDomain.VIDEO) {
                Optional<Image> decoded = FxMediaSupport.decodeScaledImage(rec.resourcePath(), 260, 180);
                assertTrue(decoded.isPresent(), "Image failed to decode cleanly: " + rec.resourcePath());
                assertTrue(decoded.get().getWidth() > 0 && decoded.get().getHeight() > 0);
            }
        }
    }

    @Test
    void matchingIsStrictDeterministicAndRespectsCategoryBoundaries() {
        MediaCatalogService catalog = MediaCatalogService.bundled();

        // Standard categories resolve strictly inside their respective media domains
        MediaAssetRecord weaving = catalog.selectCraftMedia(
                "Traditional Weaving", "Handspun Netela", "Cotton", "prod:SKU-1", 0).orElseThrow();
        assertTrue(weaving.resourcePath().contains("/crafts/textiles/"));

        MediaAssetRecord basketry = catalog.selectCraftMedia(
                "Basketry", "Harari Wall Basket", "Grass", "prod:SKU-2", 0).orElseThrow();
        assertTrue(basketry.resourcePath().contains("/crafts/basketry/"));

        MediaAssetRecord pottery = catalog.selectCraftMedia(
                "Pottery", "Gondar Clay Bowl", "Black clay", "prod:SKU-3", 0).orElseThrow();
        assertTrue(pottery.resourcePath().contains("/crafts/pottery/"));

        MediaAssetRecord coffee = catalog.selectCraftMedia(
                "Pottery", "Axum Clay Jebena Coffee Pot", "Fired clay", "prod:SKU-4", 0).orElseThrow();
        assertTrue(coffee.resourcePath().contains("/crafts/coffee/"));

        MediaAssetRecord woodwork = catalog.selectCraftMedia(
                "Wood Carving", "Kebero Drum", "Seasoned wood", "prod:SKU-5", 0).orElseThrow();
        assertTrue(woodwork.resourcePath().contains("/crafts/woodwork/"));

        MediaAssetRecord leather = catalog.selectCraftMedia(
                "Leatherwork", "Tooled Leather Shield", "Cowhide", "prod:SKU-6", 0).orElseThrow();
        assertTrue(leather.resourcePath().contains("/crafts/leather/"));

        MediaAssetRecord cross = catalog.selectCraftMedia(
                "Metalwork & Crosses", "Processional Cross", "Cast brass", "prod:SKU-7", 0).orElseThrow();
        assertTrue(cross.resourcePath().contains("/crafts/jewelry/"));

        MediaAssetRecord manuscript = catalog.selectCraftMedia(
                "Traditional Painting & Manuscripts", "Illuminated Parchment Book", "Vellum", "prod:SKU-8", 0)
                .orElseThrow();
        assertEquals("craft-leather-met-manuscript", manuscript.id());

        // Stability across restarts with fixed seed + epoch, and controlled rotation on refresh
        MediaAssetRecord weavingAgain = MediaCatalogService.loadFromClasspath(MediaCatalogService.BUNDLED_MANIFEST_RESOURCE)
                .selectCraftMedia("Traditional Weaving", "Handspun Netela", "Cotton", "prod:SKU-1", 0).orElseThrow();
        assertEquals(weaving.id(), weavingAgain.id());

        MediaAssetRecord weavingNext = catalog.selectCraftMedia(
                "Traditional Weaving", "Handspun Netela", "Cotton", "prod:SKU-1", 1).orElseThrow();
        assertTrue(weavingNext.resourcePath().contains("/crafts/textiles/"));
        assertNotEquals(weaving.id(), weavingNext.id(), "Refresh epoch should rotate within textiles");

        MediaAssetRecord harariInitial = catalog.selectCraftMedia(
                "Basketry", "Harari Wall Basket", "Grass", "prod:SKU-HARAR", 0).orElseThrow();
        MediaAssetRecord harariNext = catalog.selectCraftMedia(
                "Basketry", "Harari Wall Basket", "Grass", "prod:SKU-HARAR", 1).orElseThrow();
        assertEquals("craft-basketry-harar", harariInitial.id());
        assertEquals("craft-basketry-mesob", harariNext.id(), "Subtype anchor rotates cleanly across category pool");

        // Unmatched categories ("Other" without craft hints or "Ceremonial Beadwork") must NEVER pick random photos
        assertTrue(catalog.selectCraftMedia("Other", "Handmade Souvenir Item", "Natural fiber", "prod:SKU-9", 0)
                .isEmpty());
        assertTrue(catalog.selectCraftMedia("Ceremonial Beadwork", "Colored Strand", "Glass beads", "prod:SKU-10", 0)
                .isEmpty());

        // Artisan matching stays honest: Weaving matches, Wood Carving falls back to vector
        assertTrue(catalog.selectArtisanMedia("Netela Weaving", "Amhara", "art:1", 0).isPresent());
        assertTrue(catalog.selectArtisanMedia("Basketry", "Harar", "art:2", 0).isPresent());
        assertTrue(catalog.selectArtisanMedia("Wood carving", "Oromia", "art:3", 0).isEmpty());

        // Origin landscape matching stays honest: Lalibela/Harar/Aksum match; unphotographed regions return empty
        assertEquals("origin-harar-jugol",
                catalog.selectOriginMedia("Harar Basketmakers", "Harari", "org:1", 0).orElseThrow().id());
        assertEquals("origin-lalibela-biet-giorgis",
                catalog.selectOriginMedia("Lasta Guild", "Amhara · Lalibela", "org:2", 0).orElseThrow().id());
        assertEquals("origin-aksum-tigray",
                catalog.selectOriginMedia("Axum Quarter", "Tigray", "org:3", 0).orElseThrow().id());
        assertTrue(catalog.selectOriginMedia("Gode Oasis", "Somali", "org:4", 0).isEmpty());
    }

    @Test
    void handlesCorruptManifestMissingPathsAndAsyncFxFallbackSafely() throws Exception {
        TibebFxApp.ensureFxToolkitStarted();

        // Corrupt JSON & disallowed path handling
        assertTrue(MediaCatalogService.fromJson("{not-valid-json", p -> true).allItems().isEmpty());
        assertTrue(MediaCatalogService.fromJson("""
                {
                  "items": [
                    {
                      "id": "bad-traversal",
                      "resourcePath": "/media/../etc/passwd",
                      "domain": "CRAFT"
                    },
                    {
                      "id": "missing-file",
                      "resourcePath": "/media/does-not-exist.jpg",
                      "domain": "CRAFT"
                    }
                  ]
                }
                """, p -> MediaCatalogService.class.getResource(p) != null).allItems().isEmpty());
        assertTrue(FxMediaSupport.decodeScaledImage("/media/does-not-exist.jpg", 200, 120).isEmpty());

        // Async FX loader shows real ImageView when matched and falls back cleanly to Canvas when unmatched
        MediaCatalogService catalog = MediaCatalogService.bundled();
        MediaAssetRecord weaving = catalog.selectCraftMedia(
                "Traditional Weaving", "Netela", "Cotton", "seed-fx-1", 0).orElseThrow();

        AtomicReference<StackPane> hostRef = new AtomicReference<>();
        onFx(() -> {
            StackPane host = new StackPane();
            host.setPrefSize(224, 104);
            Label badge = FxTheme.statusBadge("ACTIVE");
            javafx.scene.layout.Region slot = new javafx.scene.layout.Region();
            slot.getProperties().put("tibeb.mediaLayer", Boolean.TRUE);
            host.getChildren().addAll(slot, badge);
            FxMediaSupport.loadCraftMedia(host, Optional.of(weaving), "Traditional Weaving",
                    224, 104, false, "Category Ref.", null);
            hostRef.set(host);
        });

        StackPane host = hostRef.get();
        waitUntil(() -> {
            AtomicReference<Boolean> ready = new AtomicReference<>(false);
            try {
                onFx(() -> ready.set(
                        !host.getChildren().isEmpty()
                                && host.getChildren().getFirst() instanceof ImageView
                                && host.getChildren().stream().anyMatch(Node -> Node instanceof Label lbl && "ACTIVE".equals(lbl.getText()))
                                && host.getChildren().stream().anyMatch(Node -> Node instanceof Label lbl && "Category Ref.".equals(lbl.getText()))));
            } catch (Exception ignored) {
            }
            return ready.get();
        }, "Async craft image + preserved badge load");

        // Unmatched category keeps Canvas vector placeholder without crash
        onFx(() -> FxMediaSupport.loadCraftMedia(host, Optional.empty(), "Ceremonial Beadwork",
                224, 104, false, null, null));
        onFx(() -> assertInstanceOf(Canvas.class, host.getChildren().getFirst()));

        // Bundled offline cultural heritage video resolves locally for on-demand playback
        Optional<String> videoUri = HomeVideoCatalog.resolvePrimaryVideoUri();
        assertTrue(videoUri.isPresent());
        assertTrue(videoUri.get().startsWith("file:/"));
        Path videoPath = Path.of(java.net.URI.create(videoUri.get()));
        assertTrue(Files.isRegularFile(videoPath) && Files.size(videoPath) > 100_000);
    }

    private static void onFx(Runnable task) throws Exception {
        if (Platform.isFxApplicationThread()) {
            task.run();
            return;
        }
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> err = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                task.run();
            } catch (Throwable t) {
                err.set(t);
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(12, TimeUnit.SECONDS), "FX timeout");
        if (err.get() != null) {
            throw new RuntimeException(err.get());
        }
    }

    private static void waitUntil(BooleanSupplier cond, String what) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(12);
        while (System.nanoTime() < deadline) {
            if (cond.getAsBoolean()) {
                return;
            }
            Thread.sleep(35);
        }
        fail("Timed out waiting for: " + what);
    }
}
