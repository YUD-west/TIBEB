package com.tibeb.ui.fx;

import javafx.application.Platform;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.stage.Window;

import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Offloads blocking SQLite, PBKDF2, ZXing QR, and Backup I/O off the JavaFX Application Thread.
 */
public final class FxAsyncRunner {

    private static final AtomicInteger THREAD_SEQ = new AtomicInteger(1);
    private static final AtomicInteger IN_FLIGHT = new AtomicInteger(0);
    private static final Object IDLE_LOCK = new Object();
    private static final ExecutorService WORKER_POOL = Executors.newCachedThreadPool(runnable -> {
        Thread t = new Thread(runnable, "tibeb-fx-worker-" + THREAD_SEQ.getAndIncrement());
        t.setDaemon(true);
        return t;
    });

    private FxAsyncRunner() {
    }

    static ExecutorService executor() {
        return WORKER_POOL;
    }

    public static <T> void run(Node ownerNode,
                               String actionLabel,
                               Callable<T> backgroundTask,
                               Consumer<T> onSuccess,
                               Consumer<String> statusSink,
                               Runnable onAuthLost) {
        run(ownerNode, actionLabel, backgroundTask, onSuccess, statusSink, onAuthLost, null);
    }

    public static <T> void run(Node ownerNode,
                               String actionLabel,
                               Callable<T> backgroundTask,
                               Consumer<T> onSuccess,
                               Consumer<String> statusSink,
                               Runnable onAuthLost,
                               Runnable onFinally) {
        Objects.requireNonNull(backgroundTask, "backgroundTask");
        runOnFx(() -> {
            if (statusSink != null) {
                statusSink.accept("Working: " + actionLabel + "...");
            }
            if (ownerNode != null) {
                ownerNode.setCursor(Cursor.WAIT);
            }
            IN_FLIGHT.incrementAndGet();
            WORKER_POOL.submit(() -> {
                T result = null;
                Throwable failure = null;
                try {
                    result = backgroundTask.call();
                } catch (Throwable ex) {
                    failure = ex;
                } finally {
                    if (IN_FLIGHT.decrementAndGet() <= 0) {
                        synchronized (IDLE_LOCK) {
                            IDLE_LOCK.notifyAll();
                        }
                    }
                }
                final T completedResult = result;
                final Throwable completedFailure = failure;
                runOnFx(() -> {
                    if (ownerNode != null) {
                        ownerNode.setCursor(Cursor.DEFAULT);
                    }
                    boolean finallyExecuted = false;
                    try {
                        if (completedFailure != null) {
                            throw completedFailure;
                        }
                        if (onFinally != null) {
                            finallyExecuted = true;
                            onFinally.run();
                        }
                        if (statusSink != null) {
                            statusSink.accept("Ready — " + actionLabel + " complete.");
                        }
                        if (onSuccess != null) {
                            onSuccess.accept(completedResult);
                        }
                    } catch (Throwable ex) {
                        if (onFinally != null && !finallyExecuted) {
                            finallyExecuted = true;
                            onFinally.run();
                        }
                        if (statusSink != null) {
                            statusSink.accept("Attention needed: " + actionLabel);
                        }
                        Window ownerWindow = ownerNode != null && ownerNode.getScene() != null
                                ? ownerNode.getScene().getWindow()
                                : null;
                        FxDialogs.handleError(ownerWindow, actionLabel, ex, onAuthLost);
                    } finally {
                        if (onFinally != null && !finallyExecuted) {
                            onFinally.run();
                        }
                    }
                });
            });
        });
    }

    public static void awaitIdle(long timeoutMs) {
        if (Platform.isFxApplicationThread()) {
            return;
        }
        long deadline = System.currentTimeMillis() + Math.max(0L, timeoutMs);
        synchronized (IDLE_LOCK) {
            while (IN_FLIGHT.get() > 0) {
                long remaining = deadline - System.currentTimeMillis();
                if (remaining <= 0L) {
                    break;
                }
                try {
                    IDLE_LOCK.wait(remaining);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
    }

    public static void runOnFx(Runnable action) {
        if (Platform.isFxApplicationThread()) {
            action.run();
        } else {
            Platform.runLater(action);
        }
    }
}
