package com.tibeb.ui;

import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import java.awt.Component;
import java.awt.Cursor;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/**
 * Offloads blocking SQLite, PBKDF2, ZXing QR, and Backup I/O off the Swing EDT via SwingWorker.
 */
public final class AsyncTaskRunner {

    private AsyncTaskRunner() {
    }

    public static <T> void run(Component owner,
                               String actionLabel,
                               Callable<T> backgroundTask,
                               Consumer<T> onSuccess,
                               Consumer<String> statusSink,
                               Runnable onAuthLost) {
        run(owner, actionLabel, backgroundTask, onSuccess, statusSink, onAuthLost, null);
    }

    public static <T> void run(Component owner,
                               String actionLabel,
                               Callable<T> backgroundTask,
                               Consumer<T> onSuccess,
                               Consumer<String> statusSink,
                               Runnable onAuthLost,
                               Runnable onFinally) {
        Objects.requireNonNull(backgroundTask, "backgroundTask");
        Runnable startTask = () -> {
            if (statusSink != null) {
                statusSink.accept("Working: " + actionLabel + "...");
            }
            Cursor previousCursor = owner != null ? owner.getCursor() : null;
            if (owner != null) {
                owner.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
            }
            SwingWorker<T, Void> worker = new SwingWorker<>() {
                @Override
                protected T doInBackground() throws Exception {
                    return backgroundTask.call();
                }

                @Override
                protected void done() {
                    if (owner != null) {
                        owner.setCursor(previousCursor != null ? previousCursor : Cursor.getDefaultCursor());
                    }
                    boolean finallyExecuted = false;
                    try {
                        T result = get();
                        if (onFinally != null) {
                            finallyExecuted = true;
                            onFinally.run();
                        }
                        if (statusSink != null) {
                            statusSink.accept("Ready — " + actionLabel + " complete.");
                        }
                        if (onSuccess != null) {
                            onSuccess.accept(result);
                        }
                    } catch (Throwable ex) {
                        if (onFinally != null && !finallyExecuted) {
                            finallyExecuted = true;
                            onFinally.run();
                        }
                        if (statusSink != null) {
                            statusSink.accept("Attention needed: " + actionLabel);
                        }
                        UiErrorHandler.handle(owner, actionLabel, ex, onAuthLost);
                    } finally {
                        if (onFinally != null && !finallyExecuted) {
                            onFinally.run();
                        }
                    }
                }
            };
            worker.execute();
        };

        if (SwingUtilities.isEventDispatchThread()) {
            startTask.run();
        } else {
            SwingUtilities.invokeLater(startTask);
        }
    }
}
