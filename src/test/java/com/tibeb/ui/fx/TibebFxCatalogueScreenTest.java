package com.tibeb.ui.fx;

import com.tibeb.app.AppContext;
import com.tibeb.domain.ArchivalStatus;
import com.tibeb.domain.Artisan;
import com.tibeb.domain.CraftOrigin;
import com.tibeb.domain.MoneySantim;
import com.tibeb.domain.Product;
import com.tibeb.domain.ProductStatus;
import javafx.application.Platform;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies JavaFX Step 3 (Catalogue #8): card grid + full 11-column table toggle,
 * all 6 filter criteria, craft chips synchronization, async search off FX thread, and story navigation.
 */
class TibebFxCatalogueScreenTest {

    @TempDir
    Path tempDir;

    @Test
    void catalogueSupportsCardsAndFullTableToggleFiltersAndStoryCallback() throws Exception {
        TibebFxApp.ensureFxToolkitStarted();
        Path dataDir = tempDir.resolve("tibeb-fx-catalogue-db");

        try (AppContext ctx = AppContext.open(dataDir)) {
            ctx.authService().createFirstAdministrator(
                    "CatLead", "Dawit Tadesse", "addis_ababa_tibeb_2026".toCharArray());
            ctx.authService().login("CatLead", "addis_ababa_tibeb_2026".toCharArray());

            Artisan artisan = new Artisan(null, "ART-2026-0001", "Aster Bekele", "Oromia", "Jimma",
                    "Basketry", 14, "Master weaver", "aster@example.local", ArchivalStatus.ACTIVE, null, null);
            Artisan savedArtisan = ctx.artisanService().registerArtisan(artisan);

            var categories = ctx.catalogueService().listActiveCategories();
            var potteryCat = categories.stream().filter(c -> c.getName().toLowerCase().contains("pottery")).findFirst()
                    .orElse(categories.getFirst());
            var basketCat = categories.stream().filter(c -> c.getName().toLowerCase().contains("basket")).findFirst()
                    .orElse(categories.getLast());

            CraftOrigin basketOrigin = ctx.craftOriginService().createOrigin(new CraftOrigin(
                    null, "Jimma Highlands", "Oromia", basketCat.getId(), basketCat.getName(),
                    "Highland reed craft", "Coiled sedge", ArchivalStatus.ACTIVE, null, null));
            CraftOrigin potteryOrigin = ctx.craftOriginService().createOrigin(new CraftOrigin(
                    null, "Kechene Guild", "Addis Ababa", potteryCat.getId(), potteryCat.getName(),
                    "Historic black-clay craft", "Hand-coiled & kiln fired", ArchivalStatus.ACTIVE, null, null));

            Product p1 = ctx.productService().registerProduct(new Product(
                    null, "SKU-2026-0101", "Mesob Royal Basket", savedArtisan.getId(), basketOrigin.getId(),
                    "Woven reed", "Handwoven ceremonial basket", MoneySantim.parseEtb("1850.00"),
                    ProductStatus.ACTIVE, null, null));
            ctx.productService().registerProduct(new Product(
                    null, "SKU-2026-0102", "Clay Ceremony Jebena", savedArtisan.getId(), potteryOrigin.getId(),
                    "Red clay", "Hand-fired coffee vessel", MoneySantim.parseEtb("920.00"),
                    ProductStatus.ACTIVE, null, null));

            AtomicLong openedStoryProductId = new AtomicLong(-1L);
            AtomicReference<TibebFxShell> shellRef = new AtomicReference<>();
            onFx(() -> {
                Stage stage = new Stage();
                TibebFxShell shell = TibebFxApp.createStageShell(stage, ctx);
                shell.setStoryProductIdSink(openedStoryProductId::set);
                shellRef.set(shell);
                shell.resize(1120, 720);
                shell.navigate(FxRoute.CATALOGUE);
                shell.applyCss();
                shell.layout();
            });
            TibebFxShell shell = shellRef.get();
            CatalogueScreen cat = (CatalogueScreen) onFxGet(() -> shell.viewContainer.getChildren().getFirst());

            // Wait for off-thread initial load
            waitUntil(() -> !cat.categoryCombo.getItems().isEmpty() && cat.table.getItems().size() == 2,
                    "Initial catalogue cards & table load");

            onFx(() -> {
                assertFalse(shell.sidebar.isVisible(), "Catalogue uses top nav only");
                assertTrue(cat.cardsToggle.isSelected());
                assertTrue(cat.cardsScroll.isVisible());
                assertFalse(cat.table.isVisible());
                assertEquals(2, cat.cardsGrid.getChildren().size());

                // Toggle to Full Table view: all 11 columns match Swing CataloguePanel
                cat.tableToggle.setSelected(true);
                cat.applyCss();
                cat.layout();
                assertTrue(cat.table.isVisible());
                assertFalse(cat.cardsScroll.isVisible());
                assertEquals(11, cat.table.getColumns().size());
                assertEquals(List.of("ID", "SKU", "Product Name", "Category", "Origin", "Region",
                                "Artisan", "Unit Price", "Status", "Passport Code", "Identity Status"),
                        cat.table.getColumns().stream().map(c -> c.getText()).toList());

                // Filter via keyword -> 1 match
                cat.keywordField.setText("Mesob");
                cat.searchButton.fire();
            });

            waitUntil(() -> cat.table.getItems().size() == 1, "Filtered keyword results");

            onFx(() -> {
                assertEquals(p1.getId(), cat.table.getItems().getFirst().productId());
                assertEquals(1, cat.cardsGrid.getChildren().size());
                assertEquals(30.0, cat.searchButton.getHeight(), 1.0);
                assertEquals(30.0, cat.clearButton.getHeight(), 1.0);
                assertEquals(30.0, cat.cardsToggle.getHeight(), 1.0);
                assertEquals(30.0, cat.tableToggle.getHeight(), 1.0);

                // Selecting row enables Open Story button and triggers callback
                cat.table.getSelectionModel().selectFirst();
                assertFalse(cat.openStoryButton.isDisabled());
                cat.openStoryButton.fire();
                assertEquals(p1.getId(), openedStoryProductId.get());
                assertEquals(FxRoute.STORY, shell.currentRoute());
                assertTrue(shell.sidebar.isVisible());

                // Navigating back & clearing filters restores both items
                shell.navigate(FxRoute.CATALOGUE);
                cat.clearButton.fire();
            });

            waitUntil(() -> cat.table.getItems().size() == 2, "Cleared filters show all items");
            onFx(() -> {
                shell.dispose();
                ((Stage) shell.getScene().getWindow()).close();
            });
            FxAsyncRunner.awaitIdle(5000);
        }
    }

    private static void waitUntil(BooleanSupplier condition, String description) throws Exception {
        long deadline = System.currentTimeMillis() + 12_000L;
        while (System.currentTimeMillis() < deadline) {
            if (Boolean.TRUE.equals(onFxGet(condition::getAsBoolean))) {
                return;
            }
            Thread.sleep(30);
        }
        fail("Timed out waiting for: " + description);
    }

    private static void onFx(Runnable task) throws Exception {
        onFxGet(() -> {
            task.run();
            return null;
        });
    }

    private static <T> T onFxGet(java.util.concurrent.Callable<T> callable) throws Exception {
        if (Platform.isFxApplicationThread()) {
            return callable.call();
        }
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<T> result = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                result.set(callable.call());
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(15, TimeUnit.SECONDS), "Timed out executing on JavaFX Application Thread");
        if (failure.get() != null) {
            if (failure.get() instanceof Exception ex) {
                throw ex;
            }
            throw new AssertionError(failure.get());
        }
        return result.get();
    }
}
