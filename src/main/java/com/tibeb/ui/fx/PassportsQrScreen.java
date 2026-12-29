package com.tibeb.ui.fx;

import com.tibeb.domain.DigitalIdentity;
import com.tibeb.domain.IdentityStatus;
import com.tibeb.domain.Product;
import com.tibeb.service.DigitalIdentityService;
import com.tibeb.service.ProductService;
import com.tibeb.service.QrCodeService;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Step 5: Functionalities #5 & #6 Digital Product Identity & Offline Self-Contained QR Generation in JavaFX 24.
 * Frames the live QR preview top & bottom with the diamond tibeb border (Passports.png).
 */
public final class PassportsQrScreen extends BorderPane implements FxView {

    private final DigitalIdentityService identityService;
    private final QrCodeService qrCodeService;
    private final ProductService productService;
    private final Consumer<String> statusSink;
    private final Runnable onAuthLost;

    final TableView<ProductIdentityRow> table = new TableView<>();

    final Button issueButton = FxTheme.primaryButton("Issue Passport (#5)");
    final Button refreshSnapshotButton = FxTheme.goldButton("Refresh Snapshot");
    final Button revokeButton = FxTheme.dangerLinkButton("Revoke");
    final Button reactivateButton = FxTheme.secondaryButton("Reactivate");
    final Button exportPngButton = FxTheme.greenButton("Export QR PNG (#6)...");

    final Label identitySummaryLabel = new Label("No product selected");
    final StackPane qrPreviewArea = new StackPane();
    final ImageView qrImageView = new ImageView();
    final Label qrStatusLabel = new Label("Select a product to view QR identity status");
    final TextArea payloadArea = new TextArea();

    private List<ProductIdentityRow> rows = List.of();
    private ProductIdentityRow selectedRow;
    private boolean mutationInFlight;
    private boolean exportInFlight;

    public PassportsQrScreen(DigitalIdentityService identityService,
                             QrCodeService qrCodeService,
                             ProductService productService,
                             Consumer<String> statusSink,
                             Runnable onAuthLost) {
        this.identityService = Objects.requireNonNull(identityService, "identityService");
        this.qrCodeService = Objects.requireNonNull(qrCodeService, "qrCodeService");
        this.productService = Objects.requireNonNull(productService, "productService");
        this.statusSink = statusSink;
        this.onAuthLost = onAuthLost;

        getStyleClass().add("tibeb-page");
        setMinSize(0, 0);

        HBox top = FxTheme.screenHeader(
                "ዲጂታል መታወቂያ እና ኪውአር",
                "Digital Identity & QR Codes",
                "Functionalities #5 & #6 — Issue offline craft passports, inspect canonical payloads, refresh stale snapshots, and export QR PNGs",
                null);
        BorderPane.setMargin(top, new Insets(0, 0, 12, 0));
        setTop(top);

        // Left table
        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        FxAdminUi.installEmptyPlaceholder(table, "No products found",
                "Register products first to issue digital passports and QR codes.", "basket");

        TableColumn<ProductIdentityRow, Number> idCol = FxAdminUi.narrowColumn("Product ID", 82);
        idCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().product().getId()));
        TableColumn<ProductIdentityRow, String> skuCol = FxAdminUi.sizedColumn(new TableColumn<>("SKU"), 115, 128);
        skuCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().product().getProductSku()));
        TableColumn<ProductIdentityRow, String> nameCol = FxAdminUi.sizedColumn(new TableColumn<>("Product Name"), 175, 205);
        nameCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().product().getName()));
        FxTheme.installEthiopicTextColumn(nameCol);
        TableColumn<ProductIdentityRow, String> prodStCol = FxAdminUi.sizedColumn(new TableColumn<>("Product Status"), 110, 120);
        prodStCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().product().getStatus().name()));
        FxTheme.installStatusBadgeColumn(prodStCol);
        TableColumn<ProductIdentityRow, String> codeCol = FxAdminUi.sizedColumn(new TableColumn<>("Passport Code"), 138, 154);
        codeCol.setCellValueFactory(c -> {
            DigitalIdentity di = c.getValue().identity();
            return new ReadOnlyStringWrapper(di != null ? di.getPassportCode() : "Not Issued");
        });
        TableColumn<ProductIdentityRow, String> idStCol = FxAdminUi.sizedColumn(new TableColumn<>("Identity Status"), 110, 120);
        idStCol.setCellValueFactory(c -> {
            DigitalIdentity di = c.getValue().identity();
            return new ReadOnlyStringWrapper(di != null ? di.getStatus().name() : "NONE");
        });
        FxTheme.installStatusBadgeColumn(idStCol);
        TableColumn<ProductIdentityRow, String> snapCol = FxAdminUi.sizedColumn(new TableColumn<>("Snapshot"), 98, 108);
        snapCol.setCellValueFactory(c -> {
            ProductIdentityRow r = c.getValue();
            return new ReadOnlyStringWrapper(r.identity() == null ? "NONE" : (r.stale() ? "STALE" : "CURRENT"));
        });
        FxTheme.installStatusBadgeColumn(snapCol);

        table.getColumns().addAll(List.of(idCol, skuCol, nameCol, prodStCol, codeCol, idStCol, snapCol));
        VBox listCard = FxTheme.card("Product Digital Passports", table);

        // Right QR Preview + Payload Card
        identitySummaryLabel.setStyle("-fx-font-weight: bold; -fx-text-fill: #3F6A3A;");
        identitySummaryLabel.setWrapText(true);

        qrImageView.setFitWidth(174);
        qrImageView.setFitHeight(174);
        qrImageView.setPreserveRatio(true);
        qrStatusLabel.getStyleClass().add("tibeb-subtitle");
        qrStatusLabel.setWrapText(true);

        qrPreviewArea.setMinHeight(184);
        qrPreviewArea.setPadding(new Insets(6));
        qrPreviewArea.getChildren().addAll(qrImageView, qrStatusLabel);
        StackPane.setAlignment(qrImageView, Pos.CENTER);
        StackPane.setAlignment(qrStatusLabel, Pos.CENTER);

        VBox qrFramedBox = new VBox(0,
                TibebVectorArt.tibebBorder(8),
                qrPreviewArea,
                TibebVectorArt.tibebBorder(8));
        qrFramedBox.getStyleClass().add("tibeb-qr-frame");

        payloadArea.setEditable(false);
        payloadArea.getStyleClass().add("tibeb-mono");
        payloadArea.setPrefRowCount(9);
        payloadArea.setMinHeight(156);
        payloadArea.setPrefHeight(172);
        payloadArea.setWrapText(true);
        FxFonts.installEthiopicInputSupport(payloadArea);

        FlowPane btnBar = FxTheme.buttonRow(
                issueButton, refreshSnapshotButton, reactivateButton, exportPngButton, revokeButton);

        VBox scrollContent = new VBox(10, identitySummaryLabel, qrFramedBox, payloadArea);
        javafx.scene.control.ScrollPane rightScroll = FxAdminUi.wrapFormScroll(scrollContent);
        rightScroll.setFitToHeight(false);

        VBox rightBody = new VBox(10, rightScroll, btnBar);
        VBox.setVgrow(rightScroll, Priority.ALWAYS);
        VBox rightCard = FxTheme.card("Live QR Preview & Canonical 9-Line Payload", rightBody);
        rightCard.setMinWidth(360);
        rightCard.setPrefWidth(420);
        rightCard.setMinHeight(0);

        setCenter(FxAdminUi.splitWorkspace(listCard, rightCard, 0.56));

        wireEvents();
        updateButtonStates();
    }

    private void wireEvents() {
        table.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> onRowSelected(n));
        issueButton.setOnAction(e -> issuePassport());
        refreshSnapshotButton.setOnAction(e -> refreshSnapshot());
        revokeButton.setOnAction(e -> revokePassport());
        reactivateButton.setOnAction(e -> reactivatePassport());
        exportPngButton.setOnAction(e -> exportPng());
    }

    @Override
    public void refreshData() {
        Long prevProdId = selectedRow != null ? selectedRow.product().getId() : null;
        FxAsyncRunner.run(this, "Loading digital identities",
                () -> {
                    List<Product> products = productService.findAll();
                    List<ProductIdentityRow> out = new ArrayList<>(products.size());
                    for (Product p : products) {
                        Optional<DigitalIdentity> idOpt = identityService.findByProductId(p.getId());
                        boolean stale = idOpt.isPresent() && identityService.isSnapshotStale(p.getId());
                        out.add(new ProductIdentityRow(p, idOpt.orElse(null), stale));
                    }
                    return out;
                },
                list -> {
                    this.rows = list == null ? List.of() : List.copyOf(list);
                    table.getItems().setAll(this.rows);
                    if (prevProdId != null) {
                        for (ProductIdentityRow r : rows) {
                            if (prevProdId.equals(r.product().getId())) {
                                table.getSelectionModel().select(r);
                                onRowSelected(r);
                                return;
                            }
                        }
                    }
                    onRowSelected(table.getSelectionModel().getSelectedItem());
                },
                statusSink,
                onAuthLost);
    }

    private void onRowSelected(ProductIdentityRow row) {
        if (row == null) {
            selectedRow = null;
            identitySummaryLabel.setText("No product selected");
            qrImageView.setImage(null);
            qrStatusLabel.setVisible(true);
            qrStatusLabel.setText("Select a product to view QR identity status");
            payloadArea.clear();
            updateButtonStates();
            return;
        }
        selectedRow = row;
        Product p = row.product();
        DigitalIdentity di = row.identity();
        if (di == null) {
            FxFonts.applyMixedText(identitySummaryLabel,
                    p.getName() + " (" + p.getProductSku() + ") — Passport not yet issued",
                    13.0, javafx.scene.paint.Color.web("#3F6A3A"), true, false, true);
            qrImageView.setImage(null);
            qrStatusLabel.setVisible(true);
            qrStatusLabel.setText("Passport not issued (" + p.getStatus().name() + ")");
            payloadArea.clear();
            updateButtonStates();
            return;
        }

        FxFonts.applyMixedText(identitySummaryLabel,
                di.getPassportCode()
                        + " [" + di.getStatus().name() + "] — "
                        + (row.stale() ? "SNAPSHOT STALE (refresh recommended)" : "Snapshot Current")
                        + " | SHA-256: " + di.getPayloadChecksum().substring(0, 16) + "...",
                13.0, javafx.scene.paint.Color.web("#3F6A3A"), true, false, true);
        payloadArea.setText(di.getQrPayload());

        if (di.getStatus() == IdentityStatus.REVOKED) {
            qrImageView.setImage(null);
            qrStatusLabel.setVisible(true);
            qrStatusLabel.setText("QR Preview Blocked — Passport is REVOKED");
            updateButtonStates();
            return;
        }

        long productId = p.getId();
        FxAsyncRunner.run(this, "Rendering QR preview",
                () -> toFxImage(qrCodeService.renderQrImage(productId, 240)),
                fxImg -> {
                    if (selectedRow != null && productId == selectedRow.product().getId()) {
                        qrStatusLabel.setVisible(false);
                        qrImageView.setImage(fxImg);
                    }
                },
                statusSink,
                onAuthLost);
        updateButtonStates();
    }

    private static Image toFxImage(BufferedImage img) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(img, "png", baos);
        return new Image(new ByteArrayInputStream(baos.toByteArray()));
    }

    private void setMutationBusy(boolean busy) {
        this.mutationInFlight = busy;
        updateButtonStates();
    }

    private void setExportBusy(boolean busy) {
        this.exportInFlight = busy;
        updateButtonStates();
    }

    private void updateButtonStates() {
        boolean activeGuard = !mutationInFlight;
        boolean hasRow = activeGuard && selectedRow != null;
        boolean hasIdentity = hasRow && selectedRow.identity() != null;
        boolean isActiveIdentity = hasIdentity && selectedRow.identity().getStatus() == IdentityStatus.ACTIVE;

        issueButton.setDisable(!(hasRow && !hasIdentity));
        refreshSnapshotButton.setDisable(!hasIdentity);
        revokeButton.setDisable(!(hasIdentity && isActiveIdentity));
        reactivateButton.setDisable(!(hasIdentity && !isActiveIdentity));
        exportPngButton.setDisable(selectedRow == null || selectedRow.identity() == null || exportInFlight);
    }

    public void issuePassport() {
        if (mutationInFlight || selectedRow == null) {
            return;
        }
        long productId = selectedRow.product().getId();
        setMutationBusy(true);
        FxAsyncRunner.run(this, "Issuing digital passport",
                () -> identityService.issuePassport(productId),
                saved -> refreshData(),
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    public void refreshSnapshot() {
        if (mutationInFlight || selectedRow == null) {
            return;
        }
        long productId = selectedRow.product().getId();
        setMutationBusy(true);
        FxAsyncRunner.run(this, "Refreshing passport snapshot",
                () -> identityService.refreshPassportSnapshot(productId),
                saved -> refreshData(),
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    public void revokePassport() {
        if (mutationInFlight || selectedRow == null) {
            return;
        }
        long productId = selectedRow.product().getId();
        setMutationBusy(true);
        FxAsyncRunner.run(this, "Revoking passport",
                () -> identityService.revokePassport(productId),
                saved -> refreshData(),
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    public void reactivatePassport() {
        if (mutationInFlight || selectedRow == null) {
            return;
        }
        long productId = selectedRow.product().getId();
        setMutationBusy(true);
        FxAsyncRunner.run(this, "Reactivating passport",
                () -> identityService.reactivatePassport(productId),
                saved -> refreshData(),
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    public void exportPng() {
        if (exportInFlight || selectedRow == null || selectedRow.identity() == null) {
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export Offline QR Passport PNG");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PNG Image (*.png)", "*.png"));
        chooser.setInitialFileName(selectedRow.identity().getPassportCode() + ".png");
        File chosen = chooser.showSaveDialog(FxAdminUi.windowOf(this));
        if (chosen == null) {
            return;
        }
        Path dest = chosen.toPath();
        if (!dest.getFileName().toString().toLowerCase().endsWith(".png")) {
            dest = dest.resolveSibling(dest.getFileName() + ".png");
        }
        exportPngToPath(selectedRow.product().getId(), dest, true);
    }

    public void exportPngToPath(long productId, Path destinationFile, boolean showConfirmation) {
        if (exportInFlight) {
            return;
        }
        setExportBusy(true);
        FxAsyncRunner.run(this, "Exporting QR PNG label",
                () -> qrCodeService.exportQrPng(productId, destinationFile, QrCodeService.DEFAULT_QR_SIZE_PX),
                written -> {
                    if (showConfirmation) {
                        FxDialogs.showMessage(FxAdminUi.windowOf(this), "QR Export Complete",
                                "QR passport PNG exported successfully:\n" + written, FxTheme.BannerKind.SUCCESS);
                    }
                },
                statusSink,
                onAuthLost,
                () -> setExportBusy(false));
    }

    public record ProductIdentityRow(Product product, DigitalIdentity identity, boolean stale) {
    }
}
