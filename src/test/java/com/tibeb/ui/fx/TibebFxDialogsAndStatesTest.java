package com.tibeb.ui.fx;

import com.tibeb.app.AppContext;
import javafx.application.Platform;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies JavaFX Step 6 (Dialogs & Feedback States):
 * First-run startup setup prompt -> Visitor continuation -> First-run admin setup with
 * mismatch error & char[] clearing -> Admin sign in -> Change password -> Banner & button sizing.
 */
class TibebFxDialogsAndStatesTest {

    @TempDir
    Path tempDir;

    @Test
    void authDialogsValidationStatesAndFirstRunLifecycleWorkEndToEnd() throws Exception {
        TibebFxApp.ensureFxToolkitStarted();
        Path dataDir = tempDir.resolve("tibeb-fx-dialogs-db");

        try (AppContext ctx = AppContext.open(dataDir)) {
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

            // 1. Trigger startup first-run setup prompt -> choose "Continue as visitor"
            onFx(shell::checkFirstRunSetupPrompt);
            FxAuthDialogs.FirstAdminSetupDialog setup1 = waitForOpenWindow(FxAuthDialogs.FirstAdminSetupDialog.class);
            onFx(() -> {
                assertEquals(30.0, setup1.submitButton.getHeight(), 1.0);
                assertEquals(30.0, setup1.visitorButton.getHeight(), 1.0);
                setup1.visitorButton.fire();
            });
            waitUntil(() -> !setup1.isShowing() && !shell.setupAdminButton.isDisabled(),
                    "First-run modal dismissed into Visitor Mode");
            assertFalse(ctx.authService().hasAnyAdministrator());

            // 2. Re-open First-Run Setup: verify mismatch inline error + field-error class + clearing, then create admin
            Platform.runLater(() -> shell.setupAdminButton.fire());
            FxAuthDialogs.FirstAdminSetupDialog setup2 = waitForOpenWindow(FxAuthDialogs.FirstAdminSetupDialog.class);
            onFx(() -> {
                setup2.fullNameField.setText("Beza Mekonnen");
                setup2.emailField.setText("beza.admin@tibeb.org");
                // Common weak password rejected immediately with field error
                setup2.passwordField.setText("password123");
                setup2.confirmField.setText("password123");
                setup2.submitButton.fire();
                assertTrue(setup2.errorBannerHost.isVisible());
                assertTrue(setup2.passwordField.getStyleClass().contains("tibeb-field-error"));

                // Verify Show/Hide password toggle synchronization + mismatch inline error + char[] clearing
                javafx.scene.control.ToggleButton showToggle =
                        (javafx.scene.control.ToggleButton) setup2.passwordField.getProperties().get("tibeb.showToggle");
                assertNotNull(showToggle);
                showToggle.fire();
                assertTrue(showToggle.isSelected());
                setup2.passwordField.setText("first_password_2026");
                javafx.scene.control.TextField plainMirror =
                        (javafx.scene.control.TextField) setup2.passwordField.getProperties().get("tibeb.plainMirror");
                assertEquals("first_password_2026", plainMirror.getText());
                assertTrue(plainMirror.isVisible());

                setup2.confirmField.setText("different_password");
                setup2.submitButton.fire();

                assertTrue(setup2.errorBannerHost.isVisible());
                assertTrue(setup2.passwordField.getStyleClass().contains("tibeb-field-error"));
                assertFalse(showToggle.isSelected(), "Clearing after submit must re-mask password toggle");
                assertEquals("", setup2.passwordField.getText());
                assertEquals("", setup2.confirmField.getText());

                setup2.passwordField.setText("admin_tibeb_1");
                setup2.confirmField.setText("admin_tibeb_1");
                assertFalse(setup2.errorBannerHost.isVisible(), "Editing password should clear inline error state");
                setup2.submitButton.fire();
            });
            waitUntil(() -> !setup2.isShowing() && ctx.authService().getCurrentAdmin().isPresent(),
                    "Initial administrator created and signed in");

            onFx(() -> {
                assertTrue(shell.adminTopMenu.isVisible());
                assertTrue(shell.adminSidebarSection.isVisible());
                assertTrue(shell.accountInfoButton.isVisible());
                assertTrue(shell.bannerHost.isVisible());
                shell.clearBanner();
                assertFalse(shell.bannerHost.isVisible());
            });
            // 3. Open Change Password modal: verify mismatch error, then update password cleanly with 8+ char password
            Platform.runLater(() -> shell.changePasswordButton.fire());
            FxAuthDialogs.ChangePasswordDialog chg = waitForOpenWindow(FxAuthDialogs.ChangePasswordDialog.class);
            onFx(() -> {
                assertEquals(30.0, chg.updateButton.getHeight(), 1.0);
                chg.currentField.setText("admin_tibeb_1");
                chg.newField.setText("loom_tibeb_2");
                chg.confirmField.setText("wrong_confirm");
                chg.updateButton.fire();

                assertTrue(chg.errorBannerHost.isVisible());
                assertEquals("", chg.currentField.getText());
                assertEquals("", chg.newField.getText());
                assertEquals("", chg.confirmField.getText());

                chg.currentField.setText("admin_tibeb_1");
                chg.newField.setText("loom_tibeb_2");
                chg.confirmField.setText("loom_tibeb_2");
                chg.updateButton.fire();
            });
            waitUntil(() -> !chg.isShowing(), "Change password completed");

            // 4. Sign out & test Sign In modal (Google button hidden when unconfigured) with email + wrong/right password
            onFx(() -> {
                shell.visitorModeButton.fire();
                assertTrue(shell.signInButton.isVisible());
                assertTrue(shell.registerButton.isVisible());
            });
            Platform.runLater(() -> shell.signInButton.fire());
            FxAuthDialogs.AdminLoginDialog login = waitForOpenWindow(FxAuthDialogs.AdminLoginDialog.class);
            onFx(() -> {
                assertEquals(30.0, login.signInButton.getHeight(), 1.0);
                assertEquals(ctx.authService().isGoogleConfigured(), login.googleButton.isVisible());
                login.usernameField.setText("beza.admin@tibeb.org");
                login.passwordField.setText("wrong_password_attempt");
                login.signInButton.fire();
            });
            waitUntil(() -> login.errorBannerHost.isVisible() && !login.signInButton.isDisabled(),
                    "Invalid login shows inline danger banner");
            onFx(() -> {
                assertEquals("", login.passwordField.getText());
                login.passwordField.setText("loom_tibeb_2");
                login.signInButton.fire();
            });
            waitUntil(() -> !login.isShowing() && ctx.authService().getCurrentAdmin().isPresent(),
                    "Admin signed in with updated 8+ char password");

            // 4b. Sign out -> Register ordinary USER -> verify USER session, no Admin menus, and Name + Email update in Account Info
            onFx(() -> shell.visitorModeButton.fire());
            Platform.runLater(() -> shell.registerButton.fire());
            FxAuthDialogs.RegisterAccountDialog regDlg = waitForOpenWindow(FxAuthDialogs.RegisterAccountDialog.class);
            onFx(() -> {
                assertEquals(ctx.authService().isGoogleConfigured(), regDlg.googleButton.isVisible());
                regDlg.fullNameField.setText("Hanna User");
                regDlg.emailField.setText("hanna.user@tibeb.org");
                regDlg.passwordField.setText("user_tibeb_1");
                regDlg.confirmField.setText("user_tibeb_1");
                regDlg.createButton.fire();
            });
            waitUntil(() -> !regDlg.isShowing() && ctx.authService().getCurrentSession().isPresent(),
                    "Normal user registered and signed in");
            onFx(() -> {
                assertTrue(ctx.authService().getCurrentAdmin().isEmpty());
                assertFalse(shell.adminTopMenu.isVisible());
                assertFalse(shell.adminSidebarSection.isVisible());
                assertTrue(shell.accountInfoButton.isVisible());
                shell.navigate(FxRoute.ARTISANS);
                assertEquals(FxRoute.CATALOGUE, shell.currentRoute());
            });
            Platform.runLater(() -> shell.accountInfoButton.fire());
            FxAuthDialogs.AccountInfoDialog acctDlg = waitForOpenWindow(FxAuthDialogs.AccountInfoDialog.class);
            onFx(() -> {
                assertEquals("hanna.user@tibeb.org", acctDlg.emailField.getText());
                acctDlg.fullNameField.setText("Hanna Updated");
                acctDlg.emailField.setText("hanna.updated@tibeb.org");
                acctDlg.saveProfileButton.fire();
            });
            waitUntil(() -> "Hanna Updated".equals(
                            ctx.authService().getCurrentSession().map(s -> s.fullName()).orElse(""))
                            && "hanna.updated@tibeb.org".equals(
                            ctx.authService().getCurrentSession().map(s -> s.email()).orElse("")),
                    "Account Info name and email update completed");
            onFx(acctDlg::close);
            waitUntil(() -> !acctDlg.isShowing(), "Account Info closed");

            // 5. Verify startup on populated DB skips FirstAdminSetupDialog and shows Admin Sign In button
            ctx.authService().logout();
            AtomicInteger setupDialogSeen = new AtomicInteger(0);
            onFx(() -> {
                Stage secondStage = new Stage();
                TibebFxShell secondShell = TibebFxApp.createStageShell(secondStage, ctx);
                secondShell.checkFirstRunSetupPrompt();
                for (Window w : Window.getWindows()) {
                    if (w instanceof FxAuthDialogs.FirstAdminSetupDialog && w.isShowing()) {
                        setupDialogSeen.incrementAndGet();
                    }
                }
                secondShell.syncSessionUi();
                secondShell.applyCss();
                secondShell.layout();
                assertEquals(0, setupDialogSeen.get());
                secondShell.dispose();
                secondStage.close();

                shell.dispose();
                ((Stage) shell.getScene().getWindow()).close();
            });
            FxAsyncRunner.awaitIdle(5000);
        }

        // Optional Google sign-in button appears cleanly when local google-oauth.properties configures a Client ID
        Path googleCfgDir = tempDir.resolve("tibeb-fx-google-cfg-db");
        java.nio.file.Files.createDirectories(googleCfgDir);
        java.nio.file.Files.writeString(
                googleCfgDir.resolve(com.tibeb.service.GoogleOAuthConfig.CONFIG_FILE_NAME),
                "clientId=sample-desktop-client.apps.googleusercontent.com\n");
        try (AppContext googleCtx = AppContext.open(googleCfgDir)) {
            assertTrue(googleCtx.authService().isGoogleConfigured());
            onFx(() -> {
                FxAuthDialogs.AdminLoginDialog googleSignIn = new FxAuthDialogs.AdminLoginDialog(
                        null, googleCtx.authService(), s -> {});
                assertTrue(googleSignIn.googleButton.isVisible());
                assertTrue(googleSignIn.googleButton.isManaged());
                googleSignIn.close();

                FxAuthDialogs.RegisterAccountDialog googleRegister = new FxAuthDialogs.RegisterAccountDialog(
                        null, googleCtx.authService(), s -> {});
                assertTrue(googleRegister.googleButton.isVisible());
                assertTrue(googleRegister.googleButton.isManaged());
                googleRegister.close();
            });
        }
    }

    private static <T extends Window> T waitForOpenWindow(Class<T> type) throws Exception {
        long deadline = System.currentTimeMillis() + 12_000L;
        while (System.currentTimeMillis() < deadline) {
            Optional<T> found = onFxGet(() -> Window.getWindows().stream()
                    .filter(type::isInstance)
                    .map(type::cast)
                    .filter(Window::isShowing)
                    .findFirst());
            if (found.isPresent()) {
                return found.get();
            }
            Thread.sleep(25);
        }
        fail("Timed out waiting for modal window: " + type.getSimpleName());
        return null;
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
