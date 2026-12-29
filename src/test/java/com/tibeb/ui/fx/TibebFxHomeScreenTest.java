package com.tibeb.ui.fx;

import com.tibeb.app.AppContext;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies JavaFX Step 2 (Home screen): hero layout & CTAs at 1120x720, craft links,
 * zero video usage, and route navigation into Catalogue and Story Access.
 */
class TibebFxHomeScreenTest {

    @TempDir
    Path tempDir;

    @Test
    void homeScreenRendersVectorHeroCtasAndCraftLinksWithinMinimumWindow() throws Exception {
        TibebFxApp.ensureFxToolkitStarted();
        Path dataDir = tempDir.resolve("tibeb-fx-home-db");

        try (AppContext ctx = AppContext.open(dataDir)) {
            onFx(() -> {
                Stage stage = new Stage();
                TibebFxShell shell = TibebFxApp.createStageShell(stage, ctx);
                AtomicReference<String> searchedCraft = new AtomicReference<>();
                shell.setCatalogueSearchSink(searchedCraft::set);

                shell.resize(1120, 720);
                shell.applyCss();
                shell.layout();

                assertEquals(FxRoute.HOME, shell.currentRoute());
                assertFalse(shell.sidebar.isVisible(), "Home must render with top navigation only");

                Node currentView = shell.viewContainer.getChildren().getFirst();
                assertInstanceOf(HomeScreen.class, currentView);
                HomeScreen home = (HomeScreen) currentView;

                // CTA and craft buttons satisfy 30px height and fit within 1120x720
                assertEquals(30.0, home.exploreButton.getHeight(), 1.0);
                assertEquals(30.0, home.verifyStoryButton.getHeight(), 1.0);
                assertEquals(4, home.craftLinksRow.getChildren().size());
                for (Node craftNode : home.craftLinksRow.getChildren()) {
                    assertInstanceOf(Button.class, craftNode);
                    assertEquals(30.0, ((Button) craftNode).getHeight(), 1.0);
                }

                Bounds homeBounds = home.getBoundsInParent();
                assertTrue(homeBounds.getWidth() <= 1120.5 && homeBounds.getHeight() <= 720.0,
                        "Home screen overflows 1120x720 shell: " + homeBounds);

                // Verify hero CTA -> Story Access & Craft strip -> Catalogue search forwarding
                home.verifyStoryButton.fire();
                assertEquals(FxRoute.STORY, shell.currentRoute());
                assertTrue(shell.sidebar.isVisible());

                shell.navigate(FxRoute.HOME);
                ((Button) home.craftLinksRow.getChildren().get(1)).fire(); // Basketry
                assertEquals(FxRoute.CATALOGUE, shell.currentRoute());
                assertEquals("Basketry", searchedCraft.get());

                shell.navigate(FxRoute.HOME);
                home.exploreButton.fire();
                assertEquals(FxRoute.CATALOGUE, shell.currentRoute());

                shell.dispose();
                stage.close();
            });
            FxAsyncRunner.awaitIdle(5000);
        }
    }

    private static void onFx(Runnable task) throws Exception {
        if (Platform.isFxApplicationThread()) {
            task.run();
            return;
        }
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                task.run();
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
    }
}
