package com.tibeb.ui.fx;

import com.tibeb.app.AppContext;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies JavaFX 24 Step 1 (Theme & Shell): bundled offline fonts, tibeb.css styling,
 * navigation mode (top nav on Home/Catalogue, sidebar on Story Access & Admin screens),
 * signed-in dual navigation reachability, role guards, Ctrl+F smart search, and 1120x720 non-overlap.
 */
class TibebFxShellTest {

    @TempDir
    Path tempDir;

    @Test
    void shellThemeNavigationRoleGuardsAndHeaderBoundsWorkAtMinimumWindowSize() throws Exception {
        TibebFxApp.ensureFxToolkitStarted();
        Path dataDir = tempDir.resolve("tibeb-fx-shell-db");

        try (AppContext ctx = AppContext.open(dataDir)) {
            onFx(() -> {
                Stage stage = new Stage();
                TibebFxShell shell = TibebFxApp.createStageShell(stage, ctx);
                Scene scene = stage.getScene();
                shell.resize(1120, 720);
                shell.applyCss();
                shell.layout();

                // Fonts & CSS loaded cleanly
                assertFalse(scene.getStylesheets().isEmpty());
                assertEquals(20.0, FxFonts.serif(20).getSize());
                assertEquals(13.0, FxFonts.ui(13).getSize());
                assertEquals(16.0, FxFonts.ethiopic(16).getSize());

                // Minimum stage dimensions & 30px / 3px button sizing on visible triggers
                assertEquals(1120.0, stage.getMinWidth());
                assertEquals(720.0, stage.getMinHeight());
                assertTrue(shell.setupAdminButton.isVisible());
                assertTrue(shell.registerButton.isVisible());
                assertTrue(shell.signInButton.isVisible());
                assertEquals(30.0, shell.setupAdminButton.getHeight(), 1.0);
                assertEquals(30.0, shell.registerButton.getHeight(), 1.0);
                assertEquals(30.0, shell.signInButton.getHeight(), 1.0);

                // Home & Catalogue use top nav only (sidebar hidden)
                assertEquals(FxRoute.HOME, shell.currentRoute());
                assertFalse(shell.sidebar.isVisible());
                assertFalse(shell.adminTopMenu.isVisible());
                assertHeaderWithinBounds(shell, 1120);

                shell.navigate(FxRoute.CATALOGUE);
                shell.applyCss();
                shell.layout();
                assertEquals(FxRoute.CATALOGUE, shell.currentRoute());
                assertFalse(shell.sidebar.isVisible());

                // Story Access uses sidebar (and Visitor Mode hides Admin section)
                shell.navigate(FxRoute.STORY);
                shell.applyCss();
                shell.layout();
                assertEquals(FxRoute.STORY, shell.currentRoute());
                assertTrue(shell.sidebar.isVisible());
                assertFalse(shell.adminSidebarSection.isVisible());

                // Unauthenticated user cannot enter Admin routes
                shell.navigate(FxRoute.ARTISANS);
                assertEquals(FxRoute.CATALOGUE, shell.currentRoute());

                // Ctrl+F accelerator expands smart search and shows route hint
                Runnable ctrlF = scene.getAccelerators().get(
                        new KeyCodeCombination(KeyCode.F, KeyCombination.CONTROL_DOWN));
                assertNotNull(ctrlF);
                ctrlF.run();
                shell.applyCss();
                shell.layout();
                assertTrue(shell.smartSearch().isOpen());
                shell.smartSearch().field().setText("TIBEB-2026-000001");
                assertTrue(shell.routeHintPill.isVisible());
                assertHeaderWithinBounds(shell, 1120);
                shell.smartSearch().reset();
                assertFalse(shell.routeHintPill.isVisible());

                // Authenticate as Admin and confirm every page reachable from both top nav & sidebar
                ctx.authService().createFirstAdministrator(
                        "FxLead", "Selamawit Bekele", "addis_ababa_tibeb_2026".toCharArray());
                ctx.authService().login("FxLead", "addis_ababa_tibeb_2026".toCharArray());
                shell.syncSessionUi();
                shell.applyCss();
                shell.layout();

                assertTrue(shell.adminTopMenu.isVisible());
                assertTrue(shell.adminSidebarSection.isVisible());
                assertEquals(30.0, shell.changePasswordButton.getHeight(), 1.0);
                assertEquals(30.0, shell.visitorModeButton.getHeight(), 1.0);
                assertEquals(FxRoute.values().length, shell.adminTopMenu.getItems().stream()
                        .filter(mi -> mi.getText() != null && !mi.getText().isBlank()).count());
                assertHeaderWithinBounds(shell, 1120);

                // Admin mode with expanded smart search stays single-row and within 1120px bounds
                shell.smartSearch().expand();
                shell.applyCss();
                shell.layout();
                assertHeaderWithinBounds(shell, 1120);

                // Return to Visitor Mode switches auth trigger to Admin Sign In (also 30px tall)
                shell.visitorModeButton.fire();
                shell.applyCss();
                shell.layout();
                assertTrue(shell.signInButton.isVisible());
                assertEquals(30.0, shell.signInButton.getHeight(), 1.0);
                assertHeaderWithinBounds(shell, 1120);

                // Register & sign in as ordinary USER: must see header cleanly without Admin menus or admin route access
                ctx.authService().registerUser("Visitor User", "visitor.user@tibeb.org", "user_tibeb_9".toCharArray());
                ctx.authService().signIn("visitor.user@tibeb.org", "user_tibeb_9".toCharArray());
                shell.syncSessionUi();
                shell.applyCss();
                shell.layout();
                assertFalse(shell.adminTopMenu.isVisible());
                assertFalse(shell.adminSidebarSection.isVisible());
                assertTrue(shell.accountInfoButton.isVisible());
                assertTrue(shell.changePasswordButton.isVisible());
                assertTrue(shell.visitorModeButton.isVisible());
                assertHeaderWithinBounds(shell, 1120);
                shell.navigate(FxRoute.ADMIN);
                assertEquals(FxRoute.CATALOGUE, shell.currentRoute());

                // Sign back out and log in as Admin to verify admin sidebar route navigation
                shell.visitorModeButton.fire();
                ctx.authService().login("FxLead", "addis_ababa_tibeb_2026".toCharArray());
                shell.syncSessionUi();
                shell.navigate(FxRoute.ARTISANS);
                shell.applyCss();
                shell.layout();
                assertEquals(FxRoute.ARTISANS, shell.currentRoute());
                assertTrue(shell.sidebar.isVisible());

                shell.dispose();
                stage.close();
            });
            FxAsyncRunner.awaitIdle(5000);
        }
    }

    private static void assertHeaderWithinBounds(TibebFxShell shell, double minWidth) {
        Bounds headerBounds = shell.headerBar.getBoundsInParent();
        assertTrue(headerBounds.getWidth() <= minWidth + 0.5,
                "Header bar overflows window width: " + headerBounds);
        assertTrue(headerBounds.getHeight() <= 54.0,
                "Header bar should stay single-row compact at 1120px: " + headerBounds);

        for (Node child : shell.headerBar.getChildren()) {
            if (!child.isVisible() || !child.isManaged()) {
                continue;
            }
            Bounds b = child.getBoundsInParent();
            assertTrue(b.getMaxX() <= headerBounds.getWidth() + 1.0,
                    "Header node exceeds right edge at " + minWidth + "px: " + b);
        }
        List<Node> headerChildren = shell.headerBar.getChildren();
        for (int i = 0; i < headerChildren.size(); i++) {
            Node a = headerChildren.get(i);
            if (!a.isVisible() || !a.isManaged()) {
                continue;
            }
            Bounds ba = a.getBoundsInParent();
            for (int j = i + 1; j < headerChildren.size(); j++) {
                Node b = headerChildren.get(j);
                if (!b.isVisible() || !b.isManaged()) {
                    continue;
                }
                Bounds bb = b.getBoundsInParent();
                assertFalse(ba.intersects(bb.getMinX() + 0.5, bb.getMinY() + 0.5,
                                Math.max(0, bb.getWidth() - 1.0), Math.max(0, bb.getHeight() - 1.0)),
                        "Header clusters overlap: " + ba + " vs " + bb);
            }
        }
        for (Button btn : List.of(shell.setupAdminButton, shell.registerButton, shell.signInButton,
                shell.accountInfoButton, shell.changePasswordButton, shell.visitorModeButton)) {
            if (btn.isVisible() && btn.isManaged()) {
                assertEquals(30.0, btn.getHeight(), 1.0, "Button height must be 30px: " + btn.getText());
            }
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
