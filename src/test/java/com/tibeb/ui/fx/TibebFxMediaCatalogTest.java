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
        assertEquals(86, photos, "Expected 86 verified offline Ethiopian photographs");
        assertEquals(3, catalog.listByDomain(MediaDomain.VIDEO).size(), "Expected heritage + Gamo woodwork + pottery video entries");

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

        assertEquals("craft-textiles-dorze-loom", catalog.selectCraftMedia(
                "Traditional Weaving", "Dorze Courtyard Loom-Woven Shawl", "Handspun cotton Dorze", "prod:weav-1", 0).orElseThrow().id());
        assertEquals("craft-textiles-gamo-buluko", catalog.selectCraftMedia(
                "Traditional Weaving", "Gamo Crimson & Saffron Buluko Wrap", "Gamo cotton buluko", "prod:weav-2", 0).orElseThrow().id());
        assertEquals("craft-textiles-wolayita-loom", catalog.selectCraftMedia(
                "Traditional Weaving", "Wolayita Cobalt & Amber Striped Gabi", "Cobalt cotton Wolayita", "prod:weav-3", 0).orElseThrow().id());
        assertEquals("craft-textiles-gurage-loom", catalog.selectCraftMedia(
                "Traditional Weaving", "Gurage Courtyard Treadle-Woven Shemma", "Shemma cotton Gurage", "prod:weav-4", 0).orElseThrow().id());
        assertEquals("craft-textiles-shewa-kemis", catalog.selectCraftMedia(
                "Traditional Weaving", "Shewa Handspun Kemis & Embroidered Shawl", "Kemis cotton Shewa", "prod:weav-5", 0).orElseThrow().id());
        assertEquals("craft-textiles-mekele-enzirt", catalog.selectCraftMedia(
                "Traditional Weaving", "Mekele Hand-Spun Fine Enzirt Thread Cloth", "Enzirt thread Mekele", "prod:weav-6", 0).orElseThrow().id());
        assertEquals("craft-textiles-asosa-spinning", catalog.selectCraftMedia(
                "Traditional Weaving", "Asosa Crimson-Edged Handspun Wrap", "Roving cotton Asosa", "prod:weav-7", 0).orElseThrow().id());
        assertEquals("craft-textiles-addis-atelier", catalog.selectCraftMedia(
                "Traditional Weaving", "Addis Ababa Shiro Meda Pleated Tibeb Dress", "Shiro Meda Addis", "prod:weav-8", 0).orElseThrow().id());

        MediaAssetRecord basketry = catalog.selectCraftMedia(
                "Basketry", "Harari Wall Basket", "Grass", "prod:SKU-2", 0).orElseThrow();
        assertTrue(basketry.resourcePath().contains("/crafts/basketry/"));

        assertEquals("craft-basketry-adere-sefed", catalog.selectCraftMedia(
                "Basketry", "Adere Polychrome Star Wall Sefed", "Coiled sedge Adere", "prod:bask-1", 0).orElseThrow().id());
        assertEquals("craft-basketry-woliso-agelgil", catalog.selectCraftMedia(
                "Basketry", "Woliso Striped Conical Food Cover", "Red hide rim Woliso", "prod:bask-2", 0).orElseThrow().id());
        assertEquals("craft-basketry-bekoji-mesob", catalog.selectCraftMedia(
                "Basketry", "Bekoji Crimson-Diamond Pedestal Mesob", "Sedge grass Bekoji", "prod:bask-3", 0).orElseThrow().id());
        assertEquals("craft-basketry-adama-mesob", catalog.selectCraftMedia(
                "Basketry", "Adama Festive Tricolor Chevron Mesob", "Tricolor straw Adama", "prod:bask-4", 0).orElseThrow().id());
        assertEquals("craft-basketry-owner-harar-muday", catalog.selectCraftMedia(
                "Basketry", "Harar Cowrie-Trimmed Muday & Sefed Suite", "Muday cowrie Harar", "prod:bask-5", 0).orElseThrow().id());
        assertEquals("craft-basketry-diredawa-archive", catalog.selectCraftMedia(
                "Basketry", "Dire Dawa Smoked Muday & Tray Archive", "Smoked reed Dire Dawa", "prod:bask-6", 0).orElseThrow().id());

        MediaAssetRecord pottery = catalog.selectCraftMedia(
                "Pottery", "Gondar Clay Bowl", "Black clay", "prod:SKU-3", 0).orElseThrow();
        assertTrue(pottery.resourcePath().contains("/crafts/pottery/"));

        assertEquals("craft-pottery-adigrat-jebena", catalog.selectCraftMedia(
                "Pottery", "Adigrat Burnished Black-Clay Jebena", "Black clay Adigrat", "prod:pot-1", 0).orElseThrow().id());
        assertEquals("craft-pottery-salale-hearthware", catalog.selectCraftMedia(
                "Pottery", "Salale Burnished Red & Black Clay Hearth Ware", "Fired clay Salale", "prod:pot-2", 0).orElseThrow().id());
        assertEquals("craft-pottery-sidama-dist", catalog.selectCraftMedia(
                "Pottery", "Sidama Lidded Red-Clay Cooking Dist Set", "Red clay Sidama", "prod:pot-3", 0).orElseThrow().id());
        assertEquals("craft-pottery-gojjam-jebena", catalog.selectCraftMedia(
                "Pottery", "Gojjam Incised Clay Gorge Jebena", "Clay Gojjam", "prod:pot-4", 0).orElseThrow().id());
        assertEquals("craft-pottery-dorze-artisan", catalog.selectCraftMedia(
                "Pottery", "Dorze Twin-Handled Ribbed Clay Jar (Ensera)", "Terracotta clay Dorze", "prod:pot-5", 0).orElseThrow().id());
        assertEquals("video-pottery-decorating", catalog.selectVideoForCategory("Pottery").orElseThrow().id());

        MediaAssetRecord coffee = catalog.selectCraftMedia(
                "Pottery", "Axum Clay Jebena Coffee Pot", "Fired clay", "prod:SKU-4", 0).orElseThrow();
        assertTrue(coffee.resourcePath().contains("/crafts/coffee/"));

        assertEquals("craft-coffee-ceremony-tasting", catalog.selectCraftMedia(
                "Ethiopian Coffee Ceremony", "Ethiopian Coffee Ceremony — Incense Tasting & First Sip", "Incense tasting buna", "prod:bunna-1", 0).orElseThrow().id());
        assertEquals("craft-coffee-ceremony-aksum-rekebot", catalog.selectCraftMedia(
                "Ethiopian Coffee Ceremony", "Ethiopian Coffee Ceremony — Aksum-Motif Rekebot & Five Ingredients", "Aksum kolo mukecha", "prod:bunna-6", 0).orElseThrow().id());
        assertEquals("craft-coffee-ceremony-fendisha", catalog.selectCraftMedia(
                "Ethiopian Coffee Ceremony", "Ethiopian Coffee Ceremony — Ketema Grass, Popcorn & Twin Jebenas", "Ketema fendisha popcorn", "prod:bunna-7", 0).orElseThrow().id());
        assertEquals("craft-coffee-ceremony-frothy", catalog.selectCraftMedia(
                "Ethiopian Coffee Ceremony", "Ethiopian Coffee Ceremony — Frothy Abol Pour in Tulip Cini", "Frothy abol tulip cini", "prod:bunna-12", 0).orElseThrow().id());
        assertEquals("craft-coffee-ceremony-coals", catalog.selectCraftMedia(
                "Ethiopian Coffee Ceremony", "Ethiopian Coffee Ceremony — Black Clay Jebena Brewing Over Glowing Coals", "Simmering kdad glowing coals", "prod:bunna-15", 0).orElseThrow().id());

        MediaAssetRecord woodwork = catalog.selectCraftMedia(
                "Wood Carving", "Kebero Drum", "Seasoned wood", "prod:SKU-5", 0).orElseThrow();
        assertTrue(woodwork.resourcePath().contains("/crafts/woodwork/"));

        assertEquals("craft-woodwork-gondar-relief", catalog.selectCraftMedia(
                "Wood Carving", "Gondar Carved Ceremonial Relief Panel", "Hardwood Gondar", "prod:wood-1", 0).orElseThrow().id());
        assertEquals("craft-woodwork-borana-borkota", catalog.selectCraftMedia(
                "Wood Carving", "Borana Carved Wooden Headrest (Borkota)", "Acacia Borana", "prod:wood-2", 0).orElseThrow().id());
        assertEquals("craft-woodwork-jimma-berchuma", catalog.selectCraftMedia(
                "Wood Carving", "Jimma Monolithic Three-Legged Stool (Berchuma)", "Cordia Jimma", "prod:wood-3", 0).orElseThrow().id());
        assertEquals("craft-woodwork-konso-combs", catalog.selectCraftMedia(
                "Wood Carving", "Konso Carved & Painted Wood Hair Combs", "Hardwood Konso", "prod:wood-4", 0).orElseThrow().id());
        assertEquals("craft-woodwork-arsi-chair", catalog.selectCraftMedia(
                "Wood Carving", "Arsi Carved Relief Timber Chair", "Juniper Arsi", "prod:wood-5", 0).orElseThrow().id());
        assertEquals("craft-woodwork-guji-goblet", catalog.selectCraftMedia(
                "Wood Carving", "Guji Carved Ceremonial Wooden Goblet", "Hardwood Guji", "prod:wood-6", 0).orElseThrow().id());
        assertEquals("craft-woodwork-ilu-mukecha", catalog.selectCraftMedia(
                "Wood Carving", "Ilubabor Carved Wooden Mukecha Mortar & Pestle", "Forest wood Ilubabor", "prod:wood-7", 0).orElseThrow().id());

        MediaAssetRecord woodVideo = catalog.selectVideoForCategory("Wood Carving").orElseThrow();
        assertEquals("video-woodwork-gamo", woodVideo.id());
        assertEquals("video-heritage-background", catalog.selectVideoForCategory("Traditional Weaving").orElseThrow().id());

        MediaAssetRecord leather = catalog.selectCraftMedia(
                "Leatherwork", "Tooled Leather Shield", "Cowhide", "prod:SKU-6", 0).orElseThrow();
        assertTrue(leather.resourcePath().contains("/crafts/leather/"));

        assertEquals("craft-leather-wollo-vessel", catalog.selectCraftMedia(
                "Leatherwork", "Wollo Burnished Rawhide Provision Vessel", "Cured rawhide Wollo", "prod:leather-1", 0).orElseThrow().id());
        assertEquals("craft-leather-bale-ciicoo", catalog.selectCraftMedia(
                "Leatherwork", "Bale Leather-Strapped Milk Vessel (Ciicoo)", "Tanned hide Bale", "prod:leather-2", 0).orElseThrow().id());
        assertEquals("craft-leather-shawa-headdress", catalog.selectCraftMedia(
                "Leatherwork", "Shawa Oromo Ceremonial Hide & Mane Headdress", "Cured hide Shawa Oromo", "prod:leather-3", 0).orElseThrow().id());
        assertEquals("craft-leather-ambo-lamd", catalog.selectCraftMedia(
                "Leatherwork", "Ambo Embroidered Ceremonial Hide Cloak (Lamd)", "Hide fleece Ambo", "prod:leather-4", 0).orElseThrow().id());
        assertEquals("craft-leather-asalla-collar", catalog.selectCraftMedia(
                "Leatherwork", "Asalla Cowrie & Plumage Leather Collar", "Cowrie hide Asalla", "prod:leather-5", 0).orElseThrow().id());
        assertEquals("craft-leather-arsi-hanfalaa", catalog.selectCraftMedia(
                "Leatherwork", "Arsi Cowrie-Studded Suede Belt (Hanfalaa)", "Ochre suede Arsi", "prod:leather-6", 0).orElseThrow().id());

        MediaAssetRecord cross = catalog.selectCraftMedia(
                "Metalwork & Crosses", "Processional Cross", "Cast brass", "prod:SKU-7", 0).orElseThrow();
        assertTrue(cross.resourcePath().contains("/crafts/jewelry/"));

        assertEquals("craft-metalwork-debark-cuffs", catalog.selectCraftMedia(
                "Metalwork & Crosses", "Debark Chased Silver Cuffs & Coil Rings", "Hand-forged silver Debark", "prod:metal-1", 0).orElseThrow().id());
        assertEquals("craft-jewelry-adwa-rosette", catalog.selectCraftMedia(
                "Jewelry", "Adwa Gold Filigree Rosette Suite", "Filigree rosette Adwa", "prod:jewel-1", 0).orElseThrow().id());
        assertEquals("craft-jewelry-shakiso-medallion", catalog.selectCraftMedia(
                "Jewelry", "Shakiso Ceremonial Medallion Necklace", "Ceremonial medallion Shakiso", "prod:jewel-2", 0).orElseThrow().id());
        assertEquals("craft-metalwork-sodo-ring", catalog.selectCraftMedia(
                "Metalwork & Crosses", "Sodo Conical-Studded Silver Ring", "Studded silver ring Sodo", "prod:metal-2", 0).orElseThrow().id());

        MediaAssetRecord manuscript = catalog.selectCraftMedia(
                "Traditional Painting & Manuscripts", "Illuminated Parchment Book", "Vellum", "prod:SKU-8", 0)
                .orElseThrow();
        assertEquals("craft-leather-met-manuscript", manuscript.id());

        assertEquals("craft-painting-harar-domestic", catalog.selectCraftMedia(
                "Traditional Painting & Manuscripts", "Harar Traditional Domestic Scene Painting", "Oil canvas Harar", "prod:paint-1", 0).orElseThrow().id());
        assertEquals("craft-manuscript-adwa-folio", catalog.selectCraftMedia(
                "Traditional Painting & Manuscripts", "Adwa Ge'ez Archival Chronicle & Manuscript Folio", "Ink calligraphy Adwa", "prod:paint-2", 0).orElseThrow().id());
        assertEquals("craft-painting-addis-portrait", catalog.selectCraftMedia(
                "Traditional Painting & Manuscripts", "Addis Ababa Heritage Portrait Study Print", "Ink print Addis Ababa", "prod:paint-3", 0).orElseThrow().id());
        assertEquals("craft-painting-lalibela-mural", catalog.selectCraftMedia(
                "Traditional Painting & Manuscripts", "Lalibela Sacred Rock-Church Fresco Study", "Earth pigment Lalibela", "prod:paint-4", 0).orElseThrow().id());
        assertEquals("craft-painting-bishoftu-lake", catalog.selectCraftMedia(
                "Traditional Painting & Manuscripts", "Bishoftu Crater Lake Twilight Canvas Painting", "Oil canvas Bishoftu", "prod:paint-5", 0).orElseThrow().id());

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

        // Artisan matching stays honest: Weaving, Basketry & Pottery match; Wood Carving falls back to vector
        assertTrue(catalog.selectArtisanMedia("Netela Weaving", "Amhara", "art:1", 0).isPresent());
        assertTrue(catalog.selectArtisanMedia("Basketry", "Harar", "art:2", 0).isPresent());
        assertTrue(catalog.selectArtisanMedia("Traditional Pottery", "Oromia", "art:4", 0).isPresent());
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

        // Bundled offline cultural heritage & craft videos resolve locally for on-demand playback
        Optional<String> videoUri = HomeVideoCatalog.resolvePrimaryVideoUri();
        assertTrue(videoUri.isPresent());
        assertTrue(videoUri.get().startsWith("file:/"));
        Path videoPath = Path.of(java.net.URI.create(videoUri.get()));
        assertTrue(Files.isRegularFile(videoPath) && Files.size(videoPath) > 100_000);

        Optional<String> gamoVideoUri = HomeVideoCatalog.resolveVideoUri("/videos/crafts/woodwork/gamo-wood-carving.mp4");
        assertTrue(gamoVideoUri.isPresent());
        assertTrue(gamoVideoUri.get().endsWith("gamo-wood-carving.mp4"));
        Path gamoPath = Path.of(java.net.URI.create(gamoVideoUri.get()));
        assertTrue(Files.isRegularFile(gamoPath) && Files.size(gamoPath) > 100_000);

        Optional<String> potteryVideoUri = HomeVideoCatalog.resolveVideoUri("/videos/crafts/pottery/pottery-decorating-clay.mp4");
        assertTrue(potteryVideoUri.isPresent());
        assertTrue(potteryVideoUri.get().endsWith("pottery-decorating-clay.mp4"));
        Path potteryVidPath = Path.of(java.net.URI.create(potteryVideoUri.get()));
        assertTrue(Files.isRegularFile(potteryVidPath) && Files.size(potteryVidPath) > 100_000);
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
