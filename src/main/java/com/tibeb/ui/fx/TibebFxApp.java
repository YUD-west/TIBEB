package com.tibeb.ui.fx;

import com.tibeb.app.AppContext;
import com.tibeb.ui.TibebBrandIcon;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Screen;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * JavaFX 24 Application entry wrapper hosting TibebFxShell and AppContext lifecycle.
 */
public final class TibebFxApp extends Application {

    private static final Logger LOG = LoggerFactory.getLogger(TibebFxApp.class);
    private static final AtomicBoolean TOOLKIT_BOOTSTRAPPED = new AtomicBoolean(false);

    private AppContext context;
    private TibebFxShell shell;
    private final AtomicBoolean closed = new AtomicBoolean(false);

    public static void launchApp(String... args) {
        Application.launch(TibebFxApp.class, args == null ? new String[0] : args);
    }

    @Override
    public void start(Stage primaryStage) {
        try {
            this.context = AppContext.openDefault();
            Runtime.getRuntime().addShutdownHook(new Thread(this::shutdown, "tibeb-shutdown"));
            this.shell = createStageShell(primaryStage, context);
            primaryStage.setOnCloseRequest(e -> shutdown());
            primaryStage.show();
            shell.checkFirstRunSetupPrompt();
        } catch (Throwable ex) {
            LOG.error("Fatal error starting TIBEB JavaFX shell", ex);
            FxDialogs.handleError(primaryStage, "Startup", ex, null);
            shutdown();
            Platform.exit();
        }
    }

    public static TibebFxShell createStageShell(Stage stage, AppContext context) {
        FxFonts.ensureLoaded();
        TibebFxShell shell = new TibebFxShell(context);
        Rectangle2D visual = Screen.getPrimary().getVisualBounds();
        double initW = visual.getWidth() > 0
                ? Math.max(1120.0, Math.min(1320.0, visual.getWidth() - 16.0))
                : 1320.0;
        double initH = visual.getHeight() > 0
                ? Math.max(720.0, Math.min(820.0, visual.getHeight() - 36.0))
                : 820.0;
        Scene scene = new Scene(shell, initW, initH);
        scene.getStylesheets().add(FxFonts.stylesheetUrl());
        shell.attachAccelerators(scene);

        stage.setTitle("TIBEB — Ethiopian Artisan Digital Identity & Craft Storytelling Platform");
        stage.setMinWidth(1120);
        stage.setMinHeight(720);
        stage.setScene(scene);
        applyWindowIcons(stage);
        return shell;
    }

    public static void ensureFxToolkitStarted() throws InterruptedException {
        if (Platform.isFxApplicationThread() || TOOLKIT_BOOTSTRAPPED.get()) {
            return;
        }
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(() -> {
                Platform.setImplicitExit(false);
                TOOLKIT_BOOTSTRAPPED.set(true);
                latch.countDown();
            });
        } catch (IllegalStateException alreadyRunning) {
            TOOLKIT_BOOTSTRAPPED.set(true);
            latch.countDown();
        }
        if (!latch.await(15, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Timed out initializing JavaFX toolkit");
        }
        FxFonts.ensureLoaded();
    }

    public static void applyWindowIcons(Stage stage) {
        if (stage == null || !stage.getIcons().isEmpty()) {
            return;
        }
        try {
            List<BufferedImage> icons = TibebBrandIcon.renderWindowIcons();
            for (BufferedImage bi : icons) {
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                ImageIO.write(bi, "png", baos);
                stage.getIcons().add(new Image(new ByteArrayInputStream(baos.toByteArray())));
            }
        } catch (Exception ex) {
            LOG.warn("Unable to populate JavaFX window icons", ex);
        }
    }

    @Override
    public void stop() {
        shutdown();
    }

    private void shutdown() {
        if (closed.compareAndSet(false, true)) {
            if (shell != null) {
                shell.dispose();
            }
            FxAsyncRunner.awaitIdle(3000);
            if (context != null) {
                LOG.info("Closing TIBEB application context...");
                context.close();
            }
        }
    }

    public static void main(String[] args) {
        launchApp(args);
    }
}
