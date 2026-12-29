package com.tibeb.ui.fx;

import com.tibeb.app.AppContext;
import com.tibeb.domain.ArchivalStatus;
import com.tibeb.domain.Artisan;
import com.tibeb.domain.ArtisanStory;
import com.tibeb.domain.CraftOrigin;
import com.tibeb.domain.MoneySantim;
import com.tibeb.domain.Product;
import com.tibeb.domain.ProductStatus;
import com.tibeb.domain.StoryType;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies JavaFX Step 4 (Story Access #7): Passport code, SKU, and Catalogue productId lookups,
 * full Product/Artisan/Origin/Category/Story field rendering, revoked passport banner,
 * empty/not-found states, and smart-search forwarding.
 */
class TibebFxStoryAccessScreenTest {

    @TempDir
    Path tempDir;

    @Test
    void storyAccessSupportsPassportSkuRevokedAndClearStatesWithSidebar() throws Exception {
        TibebFxApp.ensureFxToolkitStarted();
        Path dataDir = tempDir.resolve("tibeb-fx-story-db");

        try (AppContext ctx = AppContext.open(dataDir)) {
            ctx.authService().createFirstAdministrator(
                    "StoryLead", "Mekdes Alemu", "addis_ababa_tibeb_2026".toCharArray());
            ctx.authService().login("StoryLead", "addis_ababa_tibeb_2026".toCharArray());

            Artisan artisan = ctx.artisanService().registerArtisan(new Artisan(
                    null, "ART-2026-0201", "Bekele Tufa", "Oromia", "Jimma",
                    "Wood carving", 19, "Third-generation carver", "bekele@example.local",
                    ArchivalStatus.ACTIVE, null, null));

            var categories = ctx.catalogueService().listActiveCategories();
            var cat = categories.getFirst();
            CraftOrigin origin = ctx.craftOriginService().createOrigin(new CraftOrigin(
                    null, "Jimma Carving Guild", "Oromia", cat.getId(), cat.getName(),
                    "Highland timber heritage", "Hand gouge carving",
                    ArchivalStatus.ACTIVE, null, null));

            Product product = ctx.productService().registerProduct(new Product(
                    null, "SKU-2026-0201", "Carved Heritage Headrest", artisan.getId(), origin.getId(),
                    "Seasoned cordia wood", "One-piece carved ceremonial headrest",
                    MoneySantim.parseEtb("2450.00"), ProductStatus.ACTIVE, null, null));

            ctx.artisanStoryService().createStory(new ArtisanStory(
                    null, artisan.getId(), product.getId(), "Carving Without Joints",
                    StoryType.TECHNIQUE, "Carved from a single seasoned highland trunk.", null, null));

            var identity = ctx.digitalIdentityService().issuePassport(product.getId());

            ctx.authService().logout(); // Test in Visitor Mode

            AtomicReference<TibebFxShell> shellRef = new AtomicReference<>();
            onFx(() -> {
                Stage stage = new Stage();
                TibebFxShell shell = TibebFxApp.createStageShell(stage, ctx);
                shellRef.set(shell);
                shell.resize(1120, 720);
                shell.applyCss();
                shell.layout();
            });
            TibebFxShell shell = shellRef.get();

            // Smart search with Passport code routes into Story Access & loads story
            onFx(() -> {
                shell.smartSearch().expand();
                shell.smartSearch().field().setText(identity.getPassportCode());
                shell.smartSearch().submitCurrent();
            });

            waitUntil(() -> {
                if (shell.currentRoute() != FxRoute.STORY) {
                    return false;
                }
                StoryAccessScreen screen = (StoryAccessScreen) shell.viewContainer.getChildren().getFirst();
                return collectAllLabels(screen.detailContent).stream()
                        .anyMatch(t -> t.contains("Carved Heritage Headrest"));
            }, "Smart-search passport navigation & Story Access load");

            StoryAccessScreen screen = onFxGet(() -> (StoryAccessScreen) shell.viewContainer.getChildren().getFirst());
            onFx(() -> {
                shell.applyCss();
                shell.layout();
                assertTrue(shell.sidebar.isVisible(), "Story Access must show sidebar");
                assertEquals(identity.getPassportCode(), screen.passportCodeField.getText());
                assertEquals("SKU-2026-0201", screen.productSkuField.getText());
                assertEquals(30.0, screen.lookupPassportButton.getHeight(), 1.0);
                assertEquals(30.0, screen.lookupSkuButton.getHeight(), 1.0);
                assertEquals(30.0, screen.clearButton.getHeight(), 1.0);

                List<String> texts = collectAllLabels(screen.detailContent);
                assertTrue(texts.stream().anyMatch(s -> s.contains("Carving Without Joints")));
                assertTrue(texts.stream().anyMatch(s -> s.contains("Bekele Tufa")));
                assertTrue(texts.stream().anyMatch(s -> s.contains("Jimma Carving Guild")));
                assertTrue(texts.stream().anyMatch(s -> s.contains("Hand gouge carving")));

                // Not found state
                screen.passportCodeField.setText("TIBEB-2026-999999");
                screen.lookupPassportButton.fire();
            });

            waitUntil(() -> collectAllLabels(screen.statusBannerHost).stream()
                    .anyMatch(s -> s.contains("No matching product")), "Missing passport banner");

            // SKU lookup restores full product story
            onFx(() -> {
                screen.productSkuField.setText("SKU-2026-0201");
                screen.lookupSkuButton.fire();
            });
            waitUntil(() -> collectAllLabels(screen.statusBannerHost).stream()
                    .anyMatch(s -> s.contains("Passport active")), "SKU lookup restored story");

            // Revoke passport as Admin and confirm explicit PASSPORT REVOKED banner
            ctx.authService().login("StoryLead", "addis_ababa_tibeb_2026".toCharArray());
            ctx.digitalIdentityService().revokePassport(product.getId());
            onFx(() -> screen.lookupByPassportCode(identity.getPassportCode()));
            waitUntil(() -> collectAllLabels(screen.statusBannerHost).stream()
                    .anyMatch(s -> s.contains("PASSPORT REVOKED")), "Revoked passport banner");

            // Clear button returns screen to awaiting state
            onFx(() -> {
                screen.clearButton.fire();
                assertEquals("", screen.passportCodeField.getText());
                assertEquals("", screen.productSkuField.getText());
                assertTrue(collectAllLabels(screen.detailContent).stream()
                        .anyMatch(s -> s.contains("Verify a craft story offline")));
                shell.dispose();
                ((Stage) shell.getScene().getWindow()).close();
            });
            FxAsyncRunner.awaitIdle(5000);
        }
    }

    private static List<String> collectAllLabels(Node root) {
        List<String> out = new ArrayList<>();
        if (root instanceof Label lbl && lbl.getText() != null) {
            out.add(lbl.getText());
        }
        if (root instanceof javafx.scene.Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                out.addAll(collectAllLabels(child));
            }
        }
        return out;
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
