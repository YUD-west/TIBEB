package com.tibeb.ui.fx;

import com.tibeb.service.MediaAssetRecord;
import com.tibeb.service.MediaCatalogService;
import com.tibeb.ui.HomeVideoCatalog;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.scene.media.MediaView;
import javafx.scene.shape.Rectangle;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Asynchronous image decoding, bounded thumbnail cache, cover-fit cropping,
 * attribution badges, and on-demand offline cultural-film viewer for JavaFX screens.
 * Uses zero networking and strictly preserves TibebVectorArt placeholders
 * whenever matching open-licensed media is unavailable or unreadable.
 */
public final class FxMediaSupport {

    private static final Logger LOG = LoggerFactory.getLogger(FxMediaSupport.class);
    private static final String ROTATION_STATE_FILE = "media-rotation.state";
    private static final String PROP_REQ_TOKEN = "tibeb.media.reqToken";
    private static final int MAX_CACHED_IMAGES = 36;

    private static final AtomicLong REQUEST_SEQ = new AtomicLong(1);
    private static final AtomicInteger ROTATION_EPOCH = new AtomicInteger(loadInitialRotationEpoch());

    private static final Map<String, Image> IMAGE_CACHE = Collections.synchronizedMap(
            new LinkedHashMap<>(48, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Image> eldest) {
                    return size() > MAX_CACHED_IMAGES;
                }
            });

    private FxMediaSupport() {
    }

    public static int currentRotationEpoch() {
        return ROTATION_EPOCH.get();
    }

    public static int advanceRotationEpoch() {
        int next = ROTATION_EPOCH.incrementAndGet();
        persistRotationEpoch(next);
        return next;
    }

    static void resetRotationEpochForTest(int epoch) {
        ROTATION_EPOCH.set(epoch);
    }

    static void clearCacheForTest() {
        IMAGE_CACHE.clear();
    }

    /**
     * Renders an immediate vector placeholder into {@code host}, then asynchronously loads,
     * downscales, center-crops, and displays the matched craft/origin/artisan photo off the FX thread.
     */
    public static void loadCraftMedia(StackPane host,
                                      Optional<MediaAssetRecord> assetOpt,
                                      String fallbackCategory,
                                      double width,
                                      double height,
                                      boolean mutedPlaceholder,
                                      String rolePillText,
                                      Consumer<MediaAssetRecord> onApplied) {
        if (host == null) {
            return;
        }
        double targetW = Math.max(48, width);
        double targetH = Math.max(48, height);
        long token = REQUEST_SEQ.getAndIncrement();
        host.getProperties().put(PROP_REQ_TOKEN, token);

        applyVectorPlaceholder(host, fallbackCategory, targetW, targetH, mutedPlaceholder);
        clipRounded(host, targetW, targetH, 3.0);

        if (assetOpt == null || assetOpt.isEmpty()) {
            Tooltip.uninstall(host, null);
            if (onApplied != null) {
                onApplied.accept(null);
            }
            return;
        }

        MediaAssetRecord asset = assetOpt.get();
        String cacheKey = asset.resourcePath() + "@" + Math.round(targetW) + "x" + Math.round(targetH);
        Image cached = IMAGE_CACHE.get(cacheKey);
        if (cached != null && !cached.isError() && cached.getWidth() > 0 && cached.getHeight() > 0) {
            installPhoto(host, cached, asset, targetW, targetH, rolePillText);
            if (onApplied != null) {
                onApplied.accept(asset);
            }
            return;
        }

        CompletableFuture.supplyAsync(() -> decodeScaledImage(asset.resourcePath(), targetW, targetH),
                        FxAsyncRunner.executor())
                .thenAccept(optImg -> Platform.runLater(() -> {
                    Object active = host.getProperties().get(PROP_REQ_TOKEN);
                    if (!(active instanceof Long cur) || cur != token) {
                        return;
                    }
                    if (optImg.isPresent()) {
                        Image img = optImg.get();
                        IMAGE_CACHE.put(cacheKey, img);
                        installPhoto(host, img, asset, targetW, targetH, rolePillText);
                        if (onApplied != null) {
                            onApplied.accept(asset);
                        }
                    } else if (onApplied != null) {
                        onApplied.accept(null);
                    }
                }));
    }

    /**
     * Builds a compact cream frame displaying either matched illustrative photography or a
     * vector fallback plus an honest "Illustrative Reference" / attribution subtitle.
     */
    public static VBox buildContextMediaPanel(String heading, double width, double height) {
        VBox panel = new VBox(5);
        panel.getStyleClass().add("tibeb-media-context-panel");
        Label titleLbl = new Label(heading);
        titleLbl.getStyleClass().add("tibeb-media-context-title");

        StackPane viewport = createMediaViewport(width, height);
        Label caption = createAttributionLabel(width);

        panel.getChildren().addAll(titleLbl, viewport, caption);
        wirePanelProperties(panel, viewport, caption, width, height);
        return panel;
    }

    /**
     * Builds a sleek horizontal context bar (~78px tall) so admin forms display matched
     * craft/origin visuals immediately above fields without pushing inputs below the fold.
     */
    public static VBox buildCompactContextMediaPanel(String heading, double thumbWidth, double thumbHeight) {
        VBox panel = new VBox(4);
        panel.getStyleClass().add("tibeb-media-context-panel");
        Label titleLbl = new Label(heading);
        titleLbl.getStyleClass().add("tibeb-media-context-title");

        StackPane viewport = createMediaViewport(thumbWidth, thumbHeight);
        Label caption = createAttributionLabel(Double.MAX_VALUE);
        HBox.setHgrow(caption, javafx.scene.layout.Priority.ALWAYS);

        HBox row = new HBox(10, viewport, caption);
        row.setAlignment(Pos.CENTER_LEFT);
        panel.getChildren().addAll(titleLbl, row);
        wirePanelProperties(panel, viewport, caption, thumbWidth, thumbHeight);
        return panel;
    }

    private static StackPane createMediaViewport(double width, double height) {
        StackPane viewport = new StackPane();
        viewport.getStyleClass().add("tibeb-media-viewport");
        viewport.setMinSize(width, height);
        viewport.setPrefSize(width, height);
        viewport.setMaxSize(width, height);
        return viewport;
    }

    private static Label createAttributionLabel(double maxWidth) {
        Label caption = new Label("Vector placeholder (no matching archival photo linked)");
        caption.getStyleClass().add("tibeb-media-attribution");
        caption.setWrapText(true);
        caption.setMaxWidth(maxWidth);
        return caption;
    }

    private static void wirePanelProperties(VBox panel, StackPane viewport, Label caption, double width, double height) {
        panel.getProperties().put("tibeb.viewport", viewport);
        panel.getProperties().put("tibeb.caption", caption);
        panel.getProperties().put("tibeb.width", width);
        panel.getProperties().put("tibeb.height", height);
    }

    public static void updateContextMediaPanel(VBox panel,
                                               Optional<MediaAssetRecord> assetOpt,
                                               String fallbackCategory,
                                               String rolePillText,
                                               String emptyCaption) {
        if (panel == null) {
            return;
        }
        StackPane viewport = (StackPane) panel.getProperties().get("tibeb.viewport");
        Label caption = (Label) panel.getProperties().get("tibeb.caption");
        Double wObj = (Double) panel.getProperties().get("tibeb.width");
        Double hObj = (Double) panel.getProperties().get("tibeb.height");
        double w = wObj != null ? wObj : 220;
        double h = hObj != null ? hObj : 112;
        if (viewport == null || caption == null) {
            return;
        }
        loadCraftMedia(viewport, assetOpt, fallbackCategory, w, h, true, rolePillText, applied -> {
            if (applied != null) {
                caption.setText("Illustrative: " + applied.description() + " — " + applied.attribution());
            } else {
                caption.setText(emptyCaption != null && !emptyCaption.isBlank()
                        ? emptyCaption
                        : "Craft emblem placeholder (illustrative photo shown only for matching items)");
            }
        });
    }

    static Optional<Image> decodeScaledImage(String resourcePath, double targetW, double targetH) {
        if (resourcePath == null || resourcePath.isBlank()) {
            return Optional.empty();
        }
        try (InputStream in = FxMediaSupport.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                LOG.debug("Media resource missing from classpath: {}", resourcePath);
                return Optional.empty();
            }
            // Decode cleanly at up to 2x display dimensions so memory usage stays minimal on HiDPI displays
            double decodeW = Math.min(900.0, Math.max(200.0, targetW * 2.0));
            double decodeH = Math.min(900.0, Math.max(200.0, targetH * 2.0));
            Image img = new Image(in, decodeW, decodeH, true, true);
            if (img.isError() || img.getWidth() <= 0 || img.getHeight() <= 0) {
                LOG.warn("Corrupt or unreadable image stream at {}", resourcePath);
                return Optional.empty();
            }
            return Optional.of(img);
        } catch (Exception ex) {
            LOG.warn("Failed decoding image {}: {}", resourcePath, ex.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Opens an offline on-demand heritage film viewer dialog without blocking app startup or HomeScreen.
     */
    public static void openHeritageVideoDialog(Window owner, MediaCatalogService catalog) {
        openCraftVideoDialog(owner, catalog, null);
    }

    /**
     * Opens the offline craft-process film matching {@code categoryName} (such as Gamo wood carving
     * for Wood Carving) or falls back to the general cultural heritage reel.
     */
    public static void openCraftVideoDialog(Window owner, MediaCatalogService catalog, String categoryName) {
        MediaAssetRecord videoRec = catalog != null
                ? catalog.selectVideoForCategory(categoryName).orElse(null)
                : null;
        String videoResourcePath = videoRec != null
                ? videoRec.resourcePath()
                : "/videos/cultural-heritage/tibeb-bg-1080.mp4";
        boolean craftSpecific = videoRec != null && !"video-heritage-background".equals(videoRec.id());
        Stage dialog = new Stage();
        if (owner != null) {
            dialog.initOwner(owner);
        }
        TibebFxApp.applyWindowIcons(dialog);
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle(craftSpecific
                ? "TIBEB — " + videoRec.craftCategory() + " Craft Film"
                : "TIBEB — Offline Cultural Heritage Film");

        BorderPane root = new BorderPane();
        root.getStyleClass().add("tibeb-dialog-root");
        root.setPadding(new Insets(14));

        HBox header = FxTheme.screenHeader(
                craftSpecific ? "የእጅ ጥበብ ሂደት ፊልም" : "የጥበብ ባህላዊ ፊልም",
                craftSpecific ? videoRec.craftCategory() + " Craft Film" : "Ethiopian Cultural Heritage Film",
                videoRec != null
                        ? videoRec.description() + " (" + videoRec.license() + ")"
                        : "Bundled offline heritage reel (/videos/cultural-heritage/tibeb-bg-1080.mp4)",
                null);
        root.setTop(header);

        StackPane mediaHost = new StackPane();
        mediaHost.setStyle("-fx-background-color: #1F120C; -fx-background-radius: 3px; "
                + "-fx-border-color: #3B2218; -fx-border-radius: 3px;");
        mediaHost.setMinSize(320, 210);
        mediaHost.setPrefSize(620, 340);
        Label loadingLbl = new Label("Preparing offline heritage video from local cache...");
        loadingLbl.setStyle("-fx-text-fill: #F6EBD7; -fx-font-size: 13px;");
        mediaHost.getChildren().addAll(TibebVectorArt.mesobBasket(110, 96, false), loadingLbl);
        StackPane.setAlignment(loadingLbl, Pos.BOTTOM_CENTER);
        StackPane.setMargin(loadingLbl, new Insets(0, 0, 18, 0));
        BorderPane.setMargin(mediaHost, new Insets(10, 0, 10, 0));
        root.setCenter(mediaHost);

        Button playPauseBtn = FxTheme.primaryButton("Pause");
        Button muteBtn = FxTheme.secondaryButton("Unmute");
        Button closeBtn = FxTheme.secondaryButton("Close");
        playPauseBtn.setDisable(true);
        muteBtn.setDisable(true);

        Label statusLbl = new Label("Offline local media");
        statusLbl.getStyleClass().add("tibeb-subtitle");
        Region spacer = new Region();
        HBox.setHgrow(spacer, javafx.scene.layout.Priority.ALWAYS);
        FlowPane buttons = FxTheme.buttonRow(playPauseBtn, muteBtn, closeBtn);
        HBox footer = new HBox(12, statusLbl, spacer, buttons);
        footer.setAlignment(Pos.CENTER_LEFT);
        footer.setPadding(new Insets(4, 0, 0, 0));
        footer.setMinHeight(Region.USE_PREF_SIZE);
        root.setBottom(footer);

        final MediaPlayer[] holder = new MediaPlayer[1];
        Runnable disposePlayer = () -> {
            MediaPlayer p = holder[0];
            if (p != null) {
                holder[0] = null;
                try {
                    p.stop();
                    p.dispose();
                } catch (Exception ignored) {
                    // Best-effort cleanup on modal close
                }
            }
        };

        closeBtn.setOnAction(e -> {
            disposePlayer.run();
            dialog.close();
        });
        dialog.setOnCloseRequest(e -> disposePlayer.run());

        Scene scene = new Scene(root, 700, 560);
        FxFonts.ensureLoaded();
        scene.getStylesheets().add(FxFonts.stylesheetUrl());
        dialog.setScene(scene);
        dialog.setMinWidth(580);
        dialog.setMinHeight(500);

        CompletableFuture.supplyAsync(() -> HomeVideoCatalog.resolveVideoUri(videoResourcePath), FxAsyncRunner.executor())
                .thenAccept(uriOpt -> Platform.runLater(() -> {
                    if (!dialog.isShowing()) {
                        return;
                    }
                    if (uriOpt.isEmpty()) {
                        loadingLbl.setText("Offline heritage video asset was not found locally.");
                        statusLbl.setText("Video unavailable");
                        return;
                    }
                    try {
                        Media media = new Media(uriOpt.get());
                        MediaPlayer player = new MediaPlayer(media);
                        holder[0] = player;
                        player.setMute(true);
                        player.setCycleCount(MediaPlayer.INDEFINITE);
                        player.setOnReady(() -> {
                            playPauseBtn.setDisable(false);
                            muteBtn.setDisable(false);
                            statusLbl.setText("Playing offline (muted by default)");
                        });
                        player.setOnError(() -> {
                            statusLbl.setText("Video codec unavailable on this system — showing craft placeholder.");
                            playPauseBtn.setDisable(true);
                            muteBtn.setDisable(true);
                        });
                        MediaView view = new MediaView(player);
                        view.setPreserveRatio(true);
                        view.setFitWidth(612);
                        view.setFitHeight(332);
                        mediaHost.getChildren().setAll(view);
                        player.play();

                        playPauseBtn.setOnAction(ev -> {
                            if (player.getStatus() == MediaPlayer.Status.PLAYING) {
                                player.pause();
                                playPauseBtn.setText("Play");
                            } else {
                                player.play();
                                playPauseBtn.setText("Pause");
                            }
                        });
                        muteBtn.setOnAction(ev -> {
                            boolean nowMuted = !player.isMute();
                            player.setMute(nowMuted);
                            muteBtn.setText(nowMuted ? "Unmute" : "Mute");
                        });
                    } catch (Throwable t) {
                        LOG.warn("JavaFX MediaPlayer initialization failed: {}", t.getMessage());
                        loadingLbl.setText("MediaPlayer unavailable on this system; craft archive continues offline.");
                        statusLbl.setText("Fallback preview active");
                    }
                }));

        dialog.show();
    }

    private static void installPhoto(StackPane host,
                                     Image image,
                                     MediaAssetRecord asset,
                                     double targetW,
                                     double targetH,
                                     String rolePillText) {
        ImageView view = new ImageView(image);
        view.setPreserveRatio(true);
        view.setSmooth(true);
        view.setFitWidth(targetW);
        view.setFitHeight(targetH);

        // Center-crop landscape/square images edge-to-edge; fall back to clean centered fit for tall narrow artifacts (>2.15x ratio)
        double iw = image.getWidth();
        double ih = image.getHeight();
        double targetRatio = targetW / targetH;
        double imgRatio = iw / ih;
        double ratioMismatch = Math.max(imgRatio / targetRatio, targetRatio / imgRatio);
        if (ratioMismatch <= 2.15) {
            if (imgRatio > targetRatio) {
                double cropW = ih * targetRatio;
                double x = Math.max(0.0, (iw - cropW) * 0.5);
                view.setViewport(new Rectangle2D(x, 0.0, cropW, ih));
            } else if (imgRatio < targetRatio) {
                double cropH = iw / targetRatio;
                double y = Math.max(0.0, (ih - cropH) * 0.5);
                view.setViewport(new Rectangle2D(0.0, y, iw, cropH));
            }
        }

        // Preserve non-photo overlay badges if caller placed status badges after index 0
        Node existingFirst = host.getChildren().isEmpty() ? null : host.getChildren().getFirst();
        if (existingFirst != null && Boolean.TRUE.equals(existingFirst.getProperties().get("tibeb.mediaLayer"))) {
            host.getChildren().set(0, view);
        } else if (existingFirst != null && host.getChildren().size() > 1) {
            host.getChildren().set(0, view);
        } else {
            host.getChildren().setAll(view);
        }
        view.getProperties().put("tibeb.mediaLayer", Boolean.TRUE);

        if (rolePillText != null && !rolePillText.isBlank()) {
            host.getChildren().removeIf(n -> Boolean.TRUE.equals(n.getProperties().get("tibeb.mediaPill")));
            Label pill = new Label(rolePillText);
            pill.getStyleClass().add("tibeb-media-pill");
            pill.getProperties().put("tibeb.mediaPill", Boolean.TRUE);
            StackPane.setAlignment(pill, Pos.BOTTOM_LEFT);
            StackPane.setMargin(pill, new Insets(6));
            host.getChildren().add(pill);
        }

        StringBuilder tip = new StringBuilder();
        tip.append(asset.description())
                .append('\n').append(asset.attribution())
                .append('\n').append("License: ").append(asset.license());
        if (!asset.licenseUrl().isBlank()) {
            tip.append(" (").append(asset.licenseUrl()).append(')');
        }
        if (!asset.modifications().isBlank()) {
            tip.append('\n').append("Changes: ").append(asset.modifications());
        }
        if (!asset.sourceUrl().isBlank()) {
            tip.append('\n').append("Source: ").append(asset.sourceUrl());
        }
        Tooltip.install(host, new Tooltip(tip.toString()));
    }

    private static void applyVectorPlaceholder(StackPane host,
                                               String fallbackCategory,
                                               double targetW,
                                               double targetH,
                                               boolean muted) {
        Node placeholder = TibebVectorArt.forCraft(fallbackCategory, targetW, targetH, muted);
        placeholder.getProperties().put("tibeb.mediaLayer", Boolean.TRUE);
        host.getChildren().removeIf(n -> Boolean.TRUE.equals(n.getProperties().get("tibeb.mediaPill")));
        if (host.getChildren().isEmpty()) {
            host.getChildren().add(placeholder);
        } else if (host.getChildren().size() == 1) {
            host.getChildren().set(0, placeholder);
        } else {
            host.getChildren().set(0, placeholder);
        }
    }

    private static void clipRounded(StackPane host, double width, double height, double radius) {
        Rectangle clip = new Rectangle();
        clip.setArcWidth(radius * 2.0);
        clip.setArcHeight(radius * 2.0);
        clip.widthProperty().bind(host.widthProperty());
        clip.heightProperty().bind(host.heightProperty());
        host.setClip(clip);
    }

    private static Path resolveRotationStatePath() {
        String localAppData = System.getenv("LOCALAPPDATA");
        if (localAppData != null && !localAppData.isBlank()) {
            return Path.of(localAppData, "TIBEB", "cache", ROTATION_STATE_FILE);
        }
        return Path.of(System.getProperty("java.io.tmpdir"), ROTATION_STATE_FILE);
    }

    private static int loadInitialRotationEpoch() {
        try {
            Path p = resolveRotationStatePath();
            if (Files.isRegularFile(p)) {
                return Integer.parseInt(Files.readString(p, StandardCharsets.UTF_8).trim());
            }
        } catch (Exception ignored) {
            // Fall back to default epoch 0 cleanly when state file is unreadable
        }
        return 0;
    }

    private static void persistRotationEpoch(int epoch) {
        try {
            Path p = resolveRotationStatePath();
            Path parent = p.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(p, Integer.toString(epoch), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
            // Optional persistence; non-fatal in read-only environments
        }
    }
}
