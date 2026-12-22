package com.tibeb.ui;

import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.embed.swing.JFXPanel;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.scene.media.MediaView;
import javafx.scene.paint.Color;
import javafx.util.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.SwingUtilities;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.DoubleConsumer;

/**
 * Lightweight Swing-embedded JavaFX MediaPlayer background for full-bleed muted 1080p MP4 playback.
 * Uses aspect-fill ("cover") cropping anchored slightly upper-center (matching 50% 30% framing),
 * syncs live playback seconds for scene captions, auto-pauses when hidden, and falls back
 * seamlessly to the Java 2D motion backdrop if codecs or video files are unavailable.
 */
final class HomeVideoBackground extends JFXPanel {

    private static final Logger LOG = LoggerFactory.getLogger(HomeVideoBackground.class);
    private static final Color BACKDROP_COLOR = Color.rgb(0x0D, 0x1F, 0x18);

    private final Runnable onReadyStateChanged;
    private final DoubleConsumer onTimeSeconds;
    private final AtomicBoolean disposed = new AtomicBoolean(false);
    private final AtomicBoolean videoReady = new AtomicBoolean(false);
    private final AtomicBoolean desiredPlaying = new AtomicBoolean(false);
    private final AtomicBoolean userPaused = new AtomicBoolean(false);

    private volatile MediaPlayer mediaPlayer;
    private volatile boolean initialized;
    private volatile double currentSeconds;

    HomeVideoBackground(Runnable onReadyStateChanged, DoubleConsumer onTimeSeconds) {
        this.onReadyStateChanged = onReadyStateChanged;
        this.onTimeSeconds = onTimeSeconds;
        setOpaque(false);
        setFocusable(false);
        setVisible(false);
    }

    @Override
    public boolean contains(int x, int y) {
        // Clicks and cursor events always belong to interactive Swing controls layered above.
        return false;
    }

    boolean isVideoReady() {
        return videoReady.get() && isVisible();
    }

    boolean isUserPaused() {
        return userPaused.get();
    }

    double getCurrentSeconds() {
        return currentSeconds;
    }

    void toggleUserPause() {
        boolean nextPaused = !userPaused.get();
        userPaused.set(nextPaused);
        MediaPlayer player = this.mediaPlayer;
        if (player != null) {
            runOnFxThread(() -> {
                if (disposed.get()) {
                    return;
                }
                if (nextPaused) {
                    player.pause();
                } else if (desiredPlaying.get()) {
                    player.play();
                }
            });
        }
    }

    void startPlayback() {
        desiredPlaying.set(true);
        if (disposed.get()) {
            return;
        }
        if (!initialized) {
            initialized = true;
            initializeMediaAsync();
            return;
        }
        MediaPlayer player = this.mediaPlayer;
        if (player != null && !userPaused.get()) {
            runOnFxThread(() -> {
                if (!disposed.get() && desiredPlaying.get() && !userPaused.get()) {
                    player.play();
                }
            });
        }
    }

    void pausePlayback() {
        desiredPlaying.set(false);
        MediaPlayer player = this.mediaPlayer;
        if (player != null) {
            runOnFxThread(player::pause);
        }
    }

    void disposePlayer() {
        desiredPlaying.set(false);
        if (!disposed.compareAndSet(false, true)) {
            return;
        }
        videoReady.set(false);
        MediaPlayer player = this.mediaPlayer;
        this.mediaPlayer = null;
        if (player != null) {
            runOnFxThread(() -> {
                try {
                    player.stop();
                    player.dispose();
                } catch (Exception ex) {
                    LOG.debug("Ignoring MediaPlayer cleanup error: {}", ex.getMessage());
                }
            });
        }
    }

    private void initializeMediaAsync() {
        Optional<String> maybeUri = HomeVideoCatalog.resolvePrimaryVideoUri();
        if (maybeUri.isEmpty()) {
            LOG.info("No offline MP4 background discovered; using Java 2D fallback backdrop.");
            return;
        }
        String mediaUri = maybeUri.get();
        try {
            Platform.setImplicitExit(false);
        } catch (Throwable ignored) {
            // Safe fallback if JavaFX toolkit cannot initialize in current environment.
        }
        runOnFxThread(() -> {
            if (disposed.get()) {
                return;
            }
            try {
                Media media = new Media(mediaUri);
                MediaPlayer player = new MediaPlayer(media);
                player.setMute(true);
                player.setCycleCount(MediaPlayer.INDEFINITE);

                MediaView view = new MediaView(player);
                view.setPreserveRatio(true);
                view.setSmooth(true);

                StackPane root = new StackPane(view);
                root.setAlignment(Pos.CENTER);
                root.setStyle("-fx-background-color: #0D1F18;");

                Scene scene = new Scene(root, BACKDROP_COLOR);
                Runnable updateCoverScale = () -> applyCoverFit(view, media, scene.getWidth(), scene.getHeight());
                ChangeListener<Number> sizeListener = (obs, oldVal, newVal) -> updateCoverScale.run();
                scene.widthProperty().addListener(sizeListener);
                scene.heightProperty().addListener(sizeListener);
                media.widthProperty().addListener(sizeListener);
                media.heightProperty().addListener(sizeListener);

                player.currentTimeProperty().addListener((obs, oldTime, newTime) -> {
                    Duration d = newTime;
                    if (d != null && !d.isUnknown()) {
                        double sec = d.toSeconds();
                        currentSeconds = sec;
                        onTimeSeconds.accept(sec);
                    }
                });

                player.setOnReady(() -> {
                    if (disposed.get()) {
                        player.dispose();
                        return;
                    }
                    updateCoverScale.run();
                    videoReady.set(true);
                    SwingUtilities.invokeLater(() -> {
                        if (!disposed.get()) {
                            setVisible(true);
                            onReadyStateChanged.run();
                        }
                    });
                    if (desiredPlaying.get() && !userPaused.get()) {
                        player.play();
                    }
                });

                player.setOnError(() -> {
                    LOG.warn("JavaFX background video error ({}): {}",
                            mediaUri,
                            player.getError() == null ? "unknown" : player.getError().getMessage());
                    handleMediaFailure(player);
                });
                media.setOnError(() -> {
                    LOG.warn("JavaFX media stream error ({}): {}",
                            mediaUri,
                            media.getError() == null ? "unknown" : media.getError().getMessage());
                    handleMediaFailure(player);
                });

                this.mediaPlayer = player;
                setScene(scene);
            } catch (Throwable ex) {
                LOG.warn("Falling back to Java 2D backdrop because JavaFX media initialization failed: {}",
                        ex.getMessage());
                videoReady.set(false);
                SwingUtilities.invokeLater(() -> {
                    setVisible(false);
                    onReadyStateChanged.run();
                });
            }
        });
    }

    private void handleMediaFailure(MediaPlayer player) {
        videoReady.set(false);
        try {
            player.dispose();
        } catch (Exception ignored) {
            // Best-effort cleanup.
        }
        if (this.mediaPlayer == player) {
            this.mediaPlayer = null;
        }
        SwingUtilities.invokeLater(() -> {
            setVisible(false);
            onReadyStateChanged.run();
        });
    }

    private static void applyCoverFit(MediaView view, Media media, double paneW, double paneH) {
        if (paneW <= 0 || paneH <= 0) {
            return;
        }
        double mediaW = media.getWidth() > 0 ? media.getWidth() : 1920.0;
        double mediaH = media.getHeight() > 0 ? media.getHeight() : 1080.0;
        double scale = Math.max(paneW / mediaW, paneH / mediaH);
        double fitW = mediaW * scale;
        double fitH = mediaH * scale;
        view.setFitWidth(fitW);
        view.setFitHeight(fitH);
        // Mirror index.html object-position: 50% 30% so subjects/flag towers stay well framed vertically
        double extraH = Math.max(0.0, fitH - paneH);
        view.setTranslateY(extraH * 0.20);
    }

    private static void runOnFxThread(Runnable task) {
        try {
            Platform.runLater(task);
        } catch (IllegalStateException notInitializedYet) {
            try {
                Platform.startup(task);
            } catch (IllegalStateException startedConcurrently) {
                Platform.runLater(task);
            } catch (Throwable failedStartup) {
                LOG.warn("Unable to start JavaFX runtime for video background: {}", failedStartup.getMessage());
            }
        } catch (Throwable unexpected) {
            LOG.warn("JavaFX execution skipped: {}", unexpected.getMessage());
        }
    }
}
