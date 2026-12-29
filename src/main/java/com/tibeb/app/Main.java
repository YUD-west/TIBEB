package com.tibeb.app;

import com.tibeb.ui.fx.FxAsyncRunner;
import com.tibeb.ui.fx.FxDialogs;
import com.tibeb.ui.fx.TibebFxApp;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * TIBEB Desktop Application entry point launching the offline JavaFX 24 desktop shell.
 */
public final class Main {

    private static final Logger LOG = LoggerFactory.getLogger(Main.class);

    private Main() {
    }

    public static void main(String[] args) {
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            LOG.error("Uncaught exception on thread {}", thread.getName(), throwable);
            try {
                FxAsyncRunner.runOnFx(() -> FxDialogs.handleError(null, "Application", throwable, null));
            } catch (Throwable ignored) {
                // JavaFX toolkit may not yet be initialized on fatal early startup errors.
            }
        });

        try {
            TibebFxApp.launchApp(args);
        } catch (Throwable ex) {
            LOG.error("Fatal error starting TIBEB desktop application", ex);
        }
    }
}
