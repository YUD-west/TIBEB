package com.tibeb.app;

import com.tibeb.ui.MainFrame;
import com.tibeb.ui.TibebTheme;
import com.tibeb.ui.UiErrorHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.SwingUtilities;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * TIBEB Desktop Application entry point and lifecycle coordinator.
 */
public final class Main {

    private static final Logger LOG = LoggerFactory.getLogger(Main.class);

    private Main() {
    }

    public static void main(String[] args) {
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            LOG.error("Uncaught exception on thread {}", thread.getName(), throwable);
            SwingUtilities.invokeLater(() -> UiErrorHandler.handle(null, "Application", throwable, null));
        });

        try {
            TibebTheme.install();
            AppContext context = AppContext.openDefault();
            AtomicBoolean closed = new AtomicBoolean(false);
            Runnable closeContextOnce = () -> {
                if (closed.compareAndSet(false, true)) {
                    LOG.info("Closing TIBEB application context...");
                    context.close();
                }
            };
            Runtime.getRuntime().addShutdownHook(new Thread(closeContextOnce, "tibeb-shutdown"));

            SwingUtilities.invokeLater(() -> {
                MainFrame frame = new MainFrame(context);
                frame.addWindowListener(new WindowAdapter() {
                    @Override
                    public void windowClosed(WindowEvent e) {
                        closeContextOnce.run();
                        try {
                            javafx.application.Platform.exit();
                        } catch (Throwable ignored) {
                            // JavaFX runtime may not have been initialized.
                        }
                    }
                });
                frame.setVisible(true);
                frame.checkFirstRunSetupPrompt();
            });
        } catch (Throwable ex) {
            LOG.error("Fatal error starting TIBEB desktop application", ex);
            SwingUtilities.invokeLater(() -> UiErrorHandler.handle(null, "Startup", ex, null));
        }
    }
}
