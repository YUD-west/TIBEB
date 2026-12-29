package com.tibeb.ui.fx;

import com.tibeb.domain.DistributionChannel;
import com.tibeb.domain.MoneySantim;
import com.tibeb.domain.Product;
import com.tibeb.domain.ProductStatus;
import com.tibeb.domain.SaleLedgerView;
import com.tibeb.domain.SaleRecord;
import com.tibeb.domain.SaleRecordStatus;
import com.tibeb.service.ProductService;
import com.tibeb.service.SalesService;
import com.tibeb.ui.ComboItem;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Step 5: Functionality #9 Administrator Append-Only Sales & Product Records in JavaFX 24.
 */
public final class SalesScreen extends BorderPane implements FxView {

    private final SalesService salesService;
    private final ProductService productService;
    private final Consumer<String> statusSink;
    private final Runnable onAuthLost;

    final ComboBox<String> ledgerFilterCombo = new ComboBox<>();
    final TableView<SaleLedgerView> ledgerTable = new TableView<>();
    final Button voidSaleButton = FxTheme.dangerLinkButton("Void Selected Sale...");

    final ComboBox<ComboItem<Product>> productCombo = new ComboBox<>();
    final TextField saleRefField = new TextField();
    final Button suggestRefButton = FxTheme.secondaryButton("Suggest");
    final Spinner<Integer> quantitySpinner = new Spinner<>(1, MoneySantim.MAX_SALE_QUANTITY, 1);
    final TextField unitPriceField = new TextField();
    final Label totalPreviewLabel = new Label("0.00 ETB");
    final TextField artisanEarningField = new TextField();
    final ComboBox<DistributionChannel> channelCombo = new ComboBox<>();
    final TextField destinationField = new TextField();
    final TextField saleDateField = new TextField(LocalDate.now().toString());
    final TextArea notesArea = new TextArea();
    final Button recordSaleButton = FxTheme.primaryButton("Record Sale");
    final Button clearButton = FxTheme.secondaryButton("Clear");

    private List<SaleLedgerView> ledgerRows = List.of();
    private boolean autoPopulatePrice = true;
    private boolean mutationInFlight;

    public SalesScreen(SalesService salesService,
                       ProductService productService,
                       Consumer<String> statusSink,
                       Runnable onAuthLost) {
        this.salesService = Objects.requireNonNull(salesService, "salesService");
        this.productService = Objects.requireNonNull(productService, "productService");
        this.statusSink = statusSink;
        this.onAuthLost = onAuthLost;

        getStyleClass().add("tibeb-page");
        setMinSize(0, 0);
        FxFonts.installMixedComboCells(productCombo);
        FxFonts.installEthiopicInputSupport(saleRefField);

        ledgerFilterCombo.getItems().addAll("ALL", "RECORDED", "VOIDED");
        ledgerFilterCombo.setValue("ALL");
        Label filterLbl = new Label("Ledger Filter:");
        filterLbl.setStyle("-fx-font-weight: 600;");
        filterLbl.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        HBox filterBar = new HBox(8, filterLbl, ledgerFilterCombo);
        filterBar.setAlignment(Pos.CENTER_RIGHT);

        HBox top = FxTheme.screenHeader(
                "የሽያጭ መዝገብ",
                "Sales & Product Records",
                "Functionality #9 — Record ACTIVE product sales (santim precision) and manage append-only voided audit records",
                filterBar);
        BorderPane.setMargin(top, new Insets(0, 0, 12, 0));
        setTop(top);

        // Left ledger (all 13 columns)
        ledgerTable.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        FxAdminUi.installEmptyPlaceholder(ledgerTable, "No sales records yet",
                "Record a verified sale on the right.", "basket");

        TableColumn<SaleLedgerView, Number> idCol = FxAdminUi.narrowColumn("ID", 52);
        idCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().id()));
        TableColumn<SaleLedgerView, String> refCol = FxAdminUi.sizedColumn(new TableColumn<>("Reference"), 118, 138);
        refCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().saleReference()));
        TableColumn<SaleLedgerView, String> dateCol = FxAdminUi.sizedColumn(new TableColumn<>("Date"), 96, 106);
        dateCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().saleDate().toString()));
        TableColumn<SaleLedgerView, String> skuCol = FxAdminUi.sizedColumn(new TableColumn<>("SKU"), 112, 126);
        skuCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().productSku()));
        TableColumn<SaleLedgerView, String> prodCol = FxAdminUi.sizedColumn(new TableColumn<>("Product"), 165, 200);
        prodCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().productName()));
        FxTheme.installEthiopicTextColumn(prodCol);
        TableColumn<SaleLedgerView, String> artCol = FxAdminUi.sizedColumn(new TableColumn<>("Artisan"), 155, 185);
        artCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().artisanName()));
        FxTheme.installEthiopicTextColumn(artCol);
        TableColumn<SaleLedgerView, Number> qtyCol = FxAdminUi.narrowColumn("Qty", 54);
        qtyCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().quantity()));
        TableColumn<SaleLedgerView, String> unitCol = FxAdminUi.sizedColumn(new TableColumn<>("Unit Price"), 96, 108);
        unitCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().unitPrice().toEtbFormatted()));
        TableColumn<SaleLedgerView, String> totCol = FxAdminUi.sizedColumn(new TableColumn<>("Total"), 96, 108);
        totCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().totalAmount().toEtbFormatted()));
        TableColumn<SaleLedgerView, String> earnCol = FxAdminUi.sizedColumn(new TableColumn<>("Earning"), 96, 108);
        earnCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().artisanEarning().toEtbFormatted()));
        TableColumn<SaleLedgerView, String> chanCol = FxAdminUi.sizedColumn(new TableColumn<>("Channel"), 96, 110);
        chanCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().distributionChannel().name()));
        TableColumn<SaleLedgerView, String> stCol = FxAdminUi.sizedColumn(new TableColumn<>("Status"), 100, 112);
        stCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(
                c.getValue().recordStatus() == SaleRecordStatus.VOIDED ? "[VOIDED]" : c.getValue().recordStatus().name()));
        FxTheme.installStatusBadgeColumn(stCol);
        TableColumn<SaleLedgerView, String> voidCol = FxAdminUi.sizedColumn(new TableColumn<>("Void Reason"), 130, 175);
        voidCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(
                c.getValue().voidReason() == null ? "" : c.getValue().voidReason()));
        FxTheme.installEthiopicTextColumn(voidCol);

        ledgerTable.getColumns().addAll(List.of(
                idCol, refCol, dateCol, skuCol, prodCol, artCol, qtyCol, unitCol, totCol, earnCol, chanCol, stCol, voidCol));

        voidSaleButton.setDisable(true);
        FlowPane ledgerFooter = FxTheme.buttonRow(voidSaleButton);
        ledgerFooter.setAlignment(Pos.CENTER_RIGHT);

        VBox ledgerBody = new VBox(8, ledgerTable, ledgerFooter);
        VBox.setVgrow(ledgerTable, Priority.ALWAYS);
        VBox ledgerCard = FxTheme.card("Append-Only Sales Ledger", ledgerBody);

        // Right Record Sale Form
        quantitySpinner.setEditable(true);
        channelCombo.getItems().addAll(DistributionChannel.values());
        channelCombo.setValue(DistributionChannel.TOURIST);
        notesArea.setPrefRowCount(3);
        notesArea.setWrapText(true);
        totalPreviewLabel.getStyleClass().add("tibeb-metric-val");

        saleRefField.setPrefColumnCount(8);
        saleRefField.setMinWidth(75);
        suggestRefButton.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        HBox refRow = new HBox(6, saleRefField, suggestRefButton);
        HBox.setHgrow(saleRefField, Priority.ALWAYS);

        GridPane form = FxAdminUi.createFormGrid();
        int r = 0;
        FxAdminUi.addFormRow(form, r++, "Product *:", productCombo);
        FxAdminUi.addFormRow(form, r++, "Sale Reference:", refRow);
        FxAdminUi.addFormRow(form, r++, "Quantity *:", quantitySpinner);
        FxAdminUi.addFormRow(form, r++, "Unit Price (ETB) *:", unitPriceField);
        FxAdminUi.addFormRow(form, r++, "Calculated Total:", totalPreviewLabel);
        FxAdminUi.addFormRow(form, r++, "Artisan Earning (ETB) *:", artisanEarningField);
        FxAdminUi.addFormRow(form, r++, "Channel *:", channelCombo);
        FxAdminUi.addFormRow(form, r++, "Destination Info:", destinationField);
        FxAdminUi.addFormRow(form, r++, "Sale Date (YYYY-MM-DD) *:", saleDateField);
        FxAdminUi.addFormRow(form, r, "Notes:", notesArea);

        FlowPane btns = FxTheme.buttonRow(clearButton, recordSaleButton);
        btns.setAlignment(Pos.CENTER_RIGHT);

        VBox formBody = new VBox(10, FxAdminUi.wrapFormScroll(form), btns);
        VBox.setVgrow(formBody.getChildren().getFirst(), Priority.ALWAYS);
        VBox formCard = FxTheme.card("Record Sale (ACTIVE Products Only)", formBody);
        formCard.setMinWidth(355);
        formCard.setPrefWidth(415);

        setCenter(FxAdminUi.splitWorkspace(ledgerCard, formCard, 0.54));

        wireEvents();
    }

    private void wireEvents() {
        ledgerFilterCombo.setOnAction(e -> loadLedger());
        ledgerTable.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> updateVoidButton());
        productCombo.setOnAction(e -> {
            if (autoPopulatePrice && productCombo.getValue() != null && productCombo.getValue().value() != null) {
                unitPriceField.setText(productCombo.getValue().value().getUnitPrice().toEtbPlainString());
                updateTotalPreview();
            }
        });
        quantitySpinner.valueProperty().addListener((obs, o, n) -> updateTotalPreview());
        unitPriceField.textProperty().addListener((obs, o, n) -> updateTotalPreview());
        suggestRefButton.setOnAction(e -> suggestReference());
        clearButton.setOnAction(e -> clearForm());
        recordSaleButton.setOnAction(e -> recordSale());
        voidSaleButton.setOnAction(e -> voidSelectedSale());
    }

    @Override
    public void refreshData() {
        SaleRecordStatus stFilter = resolveStatusFilter();
        FxAsyncRunner.run(this, "Loading products & sales ledger",
                () -> new Snapshot(
                        productService.findAll().stream()
                                .filter(p -> p.getStatus() == ProductStatus.ACTIVE)
                                .toList(),
                        salesService.findLedgerViews(stFilter)),
                snap -> {
                    autoPopulatePrice = false;
                    Long prevProdId = FxAdminUi.selectedComboId(productCombo);
                    productCombo.getItems().clear();
                    for (Product p : snap.activeProducts()) {
                        productCombo.getItems().add(new ComboItem<>(
                                p.getId(),
                                p.getName() + " (" + p.getProductSku() + " — " + p.getUnitPrice().toEtbFormatted() + ")",
                                p));
                    }
                    if (prevProdId != null) {
                        FxAdminUi.selectComboById(productCombo, prevProdId);
                    } else if (!productCombo.getItems().isEmpty()) {
                        productCombo.getSelectionModel().selectFirst();
                    }
                    autoPopulatePrice = true;
                    if (unitPriceField.getText().isBlank() && productCombo.getValue() != null
                            && productCombo.getValue().value() != null) {
                        unitPriceField.setText(productCombo.getValue().value().getUnitPrice().toEtbPlainString());
                    }
                    applyLedgerRows(snap.ledger());
                    updateTotalPreview();
                },
                statusSink,
                onAuthLost);
    }

    private void loadLedger() {
        SaleRecordStatus stFilter = resolveStatusFilter();
        FxAsyncRunner.run(this, "Loading sales ledger",
                () -> salesService.findLedgerViews(stFilter),
                this::applyLedgerRows,
                statusSink,
                onAuthLost);
    }

    private void applyLedgerRows(List<SaleLedgerView> rows) {
        this.ledgerRows = rows == null ? List.of() : List.copyOf(rows);
        ledgerTable.getItems().setAll(this.ledgerRows);
        updateVoidButton();
    }

    private void setMutationBusy(boolean busy) {
        this.mutationInFlight = busy;
        recordSaleButton.setDisable(busy);
        updateVoidButton();
    }

    private void updateVoidButton() {
        SaleLedgerView sel = ledgerTable.getSelectionModel().getSelectedItem();
        boolean valid = !mutationInFlight && sel != null && sel.recordStatus() == SaleRecordStatus.RECORDED;
        voidSaleButton.setDisable(!valid);
    }

    private void updateTotalPreview() {
        try {
            quantitySpinner.commitValue();
            int qty = quantitySpinner.getValue() == null ? 1 : quantitySpinner.getValue();
            MoneySantim unit = MoneySantim.parseBoundedUnitPriceEtb(unitPriceField.getText());
            totalPreviewLabel.setText(unit.multiplyQuantity(qty).toEtbFormatted());
        } catch (RuntimeException ex) {
            totalPreviewLabel.setText("—");
        }
    }

    private void suggestReference() {
        FxAsyncRunner.run(this, "Suggesting sale reference",
                salesService::suggestNextSaleReference,
                saleRefField::setText,
                statusSink,
                onAuthLost);
    }

    public void clearForm() {
        saleRefField.clear();
        quantitySpinner.getValueFactory().setValue(1);
        artisanEarningField.clear();
        destinationField.clear();
        saleDateField.setText(LocalDate.now().toString());
        notesArea.clear();
        if (productCombo.getValue() != null && productCombo.getValue().value() != null) {
            unitPriceField.setText(productCombo.getValue().value().getUnitPrice().toEtbPlainString());
        } else {
            unitPriceField.clear();
        }
        updateTotalPreview();
    }

    public void recordSale() {
        if (mutationInFlight) {
            return;
        }
        SaleRecord draft = captureSaleDraftOnFx("Recording sale");
        if (draft == null) {
            return;
        }
        setMutationBusy(true);
        FxAsyncRunner.run(this, "Recording sale",
                () -> salesService.recordSale(draft),
                saved -> {
                    clearForm();
                    refreshData();
                },
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    private SaleRecord captureSaleDraftOnFx(String actionLabel) {
        try {
            quantitySpinner.commitValue();
            Long productId = FxAdminUi.selectedComboId(productCombo);
            int qty = quantitySpinner.getValue() == null ? 1 : quantitySpinner.getValue();
            MoneySantim unitPrice = MoneySantim.parseBoundedUnitPriceEtb(unitPriceField.getText());
            MoneySantim total = unitPrice.multiplyQuantity(qty);
            MoneySantim earning = MoneySantim.parseEtb(artisanEarningField.getText());
            LocalDate saleDate = FxTheme.parseIsoDate(saleDateField.getText(), "Sale date");
            return new SaleRecord(
                    null,
                    saleRefField.getText(),
                    productId,
                    qty,
                    unitPrice,
                    total,
                    earning,
                    channelCombo.getValue(),
                    destinationField.getText(),
                    saleDate,
                    notesArea.getText(),
                    SaleRecordStatus.RECORDED,
                    "",
                    null,
                    null,
                    null);
        } catch (RuntimeException ex) {
            if (statusSink != null) {
                statusSink.accept("Attention needed: " + actionLabel);
            }
            FxDialogs.handleError(FxAdminUi.windowOf(this), actionLabel, ex, onAuthLost);
            return null;
        }
    }

    public void voidSelectedSale() {
        if (mutationInFlight) {
            return;
        }
        SaleLedgerView target = ledgerTable.getSelectionModel().getSelectedItem();
        if (target == null) {
            return;
        }
        Optional<String> reason = FxDialogs.promptText(
                FxAdminUi.windowOf(this),
                "Void Sale Record",
                "Enter mandatory void reason for sale " + target.saleReference() + ":",
                "");
        if (reason.isEmpty()) {
            return;
        }
        voidSaleWithReason(target.id(), reason.get());
    }

    public void voidSaleWithReason(long saleId, String reason) {
        if (mutationInFlight) {
            return;
        }
        setMutationBusy(true);
        FxAsyncRunner.run(this, "Voiding sale record",
                () -> {
                    salesService.voidSale(saleId, reason);
                    return Boolean.TRUE;
                },
                ok -> refreshData(),
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    private SaleRecordStatus resolveStatusFilter() {
        String sel = ledgerFilterCombo.getValue();
        if ("RECORDED".equals(sel)) {
            return SaleRecordStatus.RECORDED;
        }
        if ("VOIDED".equals(sel)) {
            return SaleRecordStatus.VOIDED;
        }
        return null;
    }

    private record Snapshot(List<Product> activeProducts, List<SaleLedgerView> ledger) {
    }
}
