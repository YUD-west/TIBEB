package com.tibeb.ui.fx;

import com.tibeb.domain.ArchivalStatus;
import com.tibeb.domain.Artisan;
import com.tibeb.domain.CraftOrigin;
import com.tibeb.domain.MoneySantim;
import com.tibeb.domain.Product;
import com.tibeb.domain.ProductStatus;
import com.tibeb.service.ArtisanService;
import com.tibeb.service.CraftOriginService;
import com.tibeb.service.MediaCatalogService;
import com.tibeb.service.ProductService;
import com.tibeb.ui.ComboItem;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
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

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Step 5: Functionality #2 Administrator Product Registration, Option A Ownership & Lifecycle Management.
 */
public final class ProductsScreen extends BorderPane implements FxView {

    private final ProductService productService;
    private final ArtisanService artisanService;
    private final CraftOriginService originService;
    private final Consumer<String> statusSink;
    private final Runnable onAuthLost;

    final TableView<Product> table = new TableView<>();

    final TextField skuField = new TextField();
    final Button suggestSkuButton = FxTheme.secondaryButton("Suggest");
    final TextField nameField = new TextField();
    final ComboBox<ComboItem<Artisan>> artisanCombo = new ComboBox<>();
    final ComboBox<ComboItem<CraftOrigin>> originCombo = new ComboBox<>();
    final TextField materialsField = new TextField();
    final TextField unitPriceField = new TextField();
    final ComboBox<ProductStatus> statusCombo = new ComboBox<>();
    final TextArea descArea = new TextArea();
    final Label optionANote = new Label(
            "Option A rule: Artisan assignment locks permanently once linked stories or sales exist; unrelated fields remain editable even if referenced artisan/origin/category is later archived.");
    final VBox productMediaPanel = FxMediaSupport.buildCompactContextMediaPanel("Category Visual Reference (Illustrative)", 96, 62);

    final Button registerButton = FxTheme.primaryButton("Register Product");
    final Button updateButton = FxTheme.goldButton("Save Changes");
    final Button applyStatusButton = FxTheme.secondaryButton("Update Status Only");
    final Button deleteButton = FxTheme.dangerLinkButton("Delete");
    final Button clearButton = FxTheme.secondaryButton("Clear");

    private List<Product> products = List.of();
    private Map<Long, Artisan> artisanMap = Map.of();
    private Map<Long, CraftOrigin> originMap = Map.of();
    private Product selectedProduct;
    private boolean mutationInFlight;

    public ProductsScreen(ProductService productService,
                          ArtisanService artisanService,
                          CraftOriginService originService,
                          Consumer<String> statusSink,
                          Runnable onAuthLost) {
        this.productService = Objects.requireNonNull(productService, "productService");
        this.artisanService = Objects.requireNonNull(artisanService, "artisanService");
        this.originService = Objects.requireNonNull(originService, "originService");
        this.statusSink = statusSink;
        this.onAuthLost = onAuthLost;

        getStyleClass().add("tibeb-page");
        setMinSize(0, 0);
        FxFonts.installMixedComboCells(artisanCombo);
        FxFonts.installMixedComboCells(originCombo);

        HBox top = FxTheme.screenHeader(
                "የእጅ ጥበብ ምርቶች",
                "Product Registry",
                "Functionality #2 — Register handmade products, pricing (exact ETB), Option A ownership, and lifecycle statuses",
                null);
        BorderPane.setMargin(top, new Insets(0, 0, 12, 0));
        setTop(top);

        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        FxAdminUi.installEmptyPlaceholder(table, "No products registered",
                "Register handmade craft products on the right.", "pottery");

        TableColumn<Product, Number> idCol = FxAdminUi.narrowColumn("ID", 54);
        idCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().getId()));
        TableColumn<Product, String> skuCol = FxAdminUi.sizedColumn(new TableColumn<>("SKU"), 115, 130);
        skuCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getProductSku()));
        TableColumn<Product, String> nameCol = FxAdminUi.sizedColumn(new TableColumn<>("Product Name"), 175, 210);
        nameCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getName()));
        FxTheme.installEthiopicTextColumn(nameCol);
        TableColumn<Product, String> artCol = FxAdminUi.sizedColumn(new TableColumn<>("Artisan"), 160, 190);
        artCol.setCellValueFactory(c -> {
            Artisan a = artisanMap.get(c.getValue().getArtisanId());
            return new ReadOnlyStringWrapper(a != null ? a.getFullName() : "#" + c.getValue().getArtisanId());
        });
        FxTheme.installEthiopicTextColumn(artCol);
        TableColumn<Product, String> origCol = FxAdminUi.sizedColumn(new TableColumn<>("Origin"), 135, 160);
        origCol.setCellValueFactory(c -> {
            CraftOrigin o = originMap.get(c.getValue().getOriginId());
            return new ReadOnlyStringWrapper(o != null ? o.getOriginName() : "#" + c.getValue().getOriginId());
        });
        FxTheme.installEthiopicTextColumn(origCol);
        TableColumn<Product, String> matCol = FxAdminUi.sizedColumn(new TableColumn<>("Materials"), 155, 185);
        matCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getMaterials()));
        FxTheme.installEthiopicTextColumn(matCol);
        TableColumn<Product, String> priceCol = FxAdminUi.sizedColumn(new TableColumn<>("Unit Price"), 96, 110);
        priceCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getUnitPrice().toEtbFormatted()));
        TableColumn<Product, String> stCol = FxAdminUi.sizedColumn(new TableColumn<>("Status"), 96, 108);
        stCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getStatus().name()));
        FxTheme.installStatusBadgeColumn(stCol);
        table.getColumns().addAll(List.of(idCol, skuCol, nameCol, artCol, origCol, matCol, priceCol, stCol));

        VBox listCard = FxTheme.card("Registered Products", table);

        optionANote.getStyleClass().add("tibeb-subtitle");
        optionANote.setWrapText(true);
        statusCombo.getItems().addAll(ProductStatus.values());
        statusCombo.setValue(ProductStatus.ACTIVE);
        descArea.setPrefRowCount(4);
        descArea.setWrapText(true);

        skuField.setPrefColumnCount(8);
        skuField.setMinWidth(75);
        suggestSkuButton.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        HBox skuRow = new HBox(6, skuField, suggestSkuButton);
        HBox.setHgrow(skuField, Priority.ALWAYS);
        FxFonts.installEthiopicInputSupport(skuField);

        GridPane formGrid = FxAdminUi.createFormGrid();
        int r = 0;
        FxAdminUi.addFormRow(formGrid, r++, "Product SKU:", skuRow);
        FxAdminUi.addFormRow(formGrid, r++, "Product Name *:", nameField);
        FxAdminUi.addFormRow(formGrid, r++, "Artisan *:", artisanCombo);
        FxAdminUi.addFormRow(formGrid, r++, "Craft Origin *:", originCombo);
        FxAdminUi.addFormRow(formGrid, r++, "Materials *:", materialsField);
        FxAdminUi.addFormRow(formGrid, r++, "Unit Price (ETB) *:", unitPriceField);
        FxAdminUi.addFormRow(formGrid, r++, "Status:", statusCombo);
        FxAdminUi.addFormRow(formGrid, r, "Description:", descArea);

        FlowPane btns = FxTheme.buttonRow(
                registerButton, updateButton, applyStatusButton, clearButton, deleteButton);

        VBox formBody = new VBox(8, optionANote, productMediaPanel, FxAdminUi.wrapFormScroll(formGrid), btns);
        VBox.setVgrow(formBody.getChildren().get(2), Priority.ALWAYS);
        VBox formCard = FxTheme.card("Product Form", formBody);
        formCard.setMinWidth(350);
        formCard.setPrefWidth(400);

        setCenter(FxAdminUi.splitWorkspace(listCard, formCard, 0.56));

        wireEvents();
        updateButtonStates();
        updateProductMediaPreview();
    }

    private void wireEvents() {
        table.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> onRowSelected(n));
        originCombo.valueProperty().addListener((obs, o, n) -> updateProductMediaPreview());
        nameField.textProperty().addListener((obs, o, n) -> updateProductMediaPreview());
        materialsField.textProperty().addListener((obs, o, n) -> updateProductMediaPreview());
        suggestSkuButton.setOnAction(e -> suggestSku());
        clearButton.setOnAction(e -> clearForm());
        registerButton.setOnAction(e -> registerProduct());
        updateButton.setOnAction(e -> updateProduct());
        applyStatusButton.setOnAction(e -> applyStatusOnly());
        deleteButton.setOnAction(e -> deleteProduct());
    }

    @Override
    public void refreshData() {
        FxAsyncRunner.run(this, "Loading products",
                () -> new Snapshot(productService.findAll(), artisanService.findAll(), originService.findAll()),
                snap -> {
                    this.products = snap.products() == null ? List.of() : List.copyOf(snap.products());

                    Long prevArtId = FxAdminUi.selectedComboId(artisanCombo);
                    Map<Long, Artisan> am = new HashMap<>();
                    artisanCombo.getItems().clear();
                    for (Artisan a : snap.artisans()) {
                        am.put(a.getId(), a);
                        String label = a.getFullName() + " (" + a.getArtisanCode() + ")"
                                + (a.getStatus() == ArchivalStatus.ARCHIVED ? " [ARCHIVED]" : "");
                        artisanCombo.getItems().add(new ComboItem<>(a.getId(), label, a));
                    }
                    this.artisanMap = am;
                    if (prevArtId != null) {
                        FxAdminUi.selectComboById(artisanCombo, prevArtId);
                    } else if (!artisanCombo.getItems().isEmpty()) {
                        artisanCombo.getSelectionModel().selectFirst();
                    }

                    Long prevOrgId = FxAdminUi.selectedComboId(originCombo);
                    Map<Long, CraftOrigin> om = new HashMap<>();
                    originCombo.getItems().clear();
                    for (CraftOrigin o : snap.origins()) {
                        om.put(o.getId(), o);
                        String label = o.getOriginName() + " (" + o.getRegion() + ")"
                                + (o.getStatus() == ArchivalStatus.ARCHIVED ? " [ARCHIVED]" : "");
                        originCombo.getItems().add(new ComboItem<>(o.getId(), label, o));
                    }
                    this.originMap = om;
                    if (prevOrgId != null) {
                        FxAdminUi.selectComboById(originCombo, prevOrgId);
                    } else if (!originCombo.getItems().isEmpty()) {
                        originCombo.getSelectionModel().selectFirst();
                    }

                    table.getItems().setAll(this.products);
                    reselect();
                },
                statusSink,
                onAuthLost);
    }

    private void reselect() {
        if (selectedProduct == null || selectedProduct.getId() == null) {
            return;
        }
        Long id = selectedProduct.getId();
        for (Product p : products) {
            if (id.equals(p.getId())) {
                table.getSelectionModel().select(p);
                onRowSelected(p);
                return;
            }
        }
        clearForm();
    }

    private void onRowSelected(Product p) {
        if (p == null) {
            selectedProduct = null;
            updateButtonStates();
            return;
        }
        selectedProduct = p;
        skuField.setText(p.getProductSku());
        nameField.setText(p.getName());
        FxAdminUi.selectComboById(artisanCombo, p.getArtisanId());
        FxAdminUi.selectComboById(originCombo, p.getOriginId());
        materialsField.setText(p.getMaterials());
        unitPriceField.setText(p.getUnitPrice().toEtbPlainString());
        statusCombo.setValue(p.getStatus());
        descArea.setText(p.getDescription());
        updateButtonStates();
        updateProductMediaPreview();
    }

    private void setMutationBusy(boolean busy) {
        this.mutationInFlight = busy;
        updateButtonStates();
    }

    private void updateButtonStates() {
        boolean hasSel = !mutationInFlight && selectedProduct != null && selectedProduct.getId() != null;
        registerButton.setDisable(mutationInFlight);
        updateButton.setDisable(!hasSel);
        applyStatusButton.setDisable(!hasSel);
        deleteButton.setDisable(!hasSel);
    }

    public void clearForm() {
        table.getSelectionModel().clearSelection();
        selectedProduct = null;
        skuField.clear();
        nameField.clear();
        if (!artisanCombo.getItems().isEmpty()) artisanCombo.getSelectionModel().selectFirst();
        if (!originCombo.getItems().isEmpty()) originCombo.getSelectionModel().selectFirst();
        materialsField.clear();
        unitPriceField.clear();
        statusCombo.setValue(ProductStatus.ACTIVE);
        descArea.clear();
        updateButtonStates();
        updateProductMediaPreview();
    }

    private void updateProductMediaPreview() {
        ComboItem<CraftOrigin> orgItem = originCombo.getValue();
        CraftOrigin origin = orgItem != null ? orgItem.value() : null;
        String category = origin != null ? origin.getCraftCategoryName() : "";
        String originMeta = origin != null ? origin.getOriginName() + " " + origin.getRegion() : "";
        String title = nameField.getText();
        String materials = materialsField.getText();
        String seed = selectedProduct != null && selectedProduct.getProductSku() != null
                ? "prod:" + selectedProduct.getProductSku()
                : "cat:" + category + ":" + title;
        FxMediaSupport.updateContextMediaPanel(
                productMediaPanel,
                MediaCatalogService.bundled().selectCraftMedia(
                        category, title, materials + " " + originMeta, seed, FxMediaSupport.currentRotationEpoch()),
                category,
                "Category Ref.",
                "Vector craft emblem (illustrative photo shown for matched categories)");
    }

    private void suggestSku() {
        FxAsyncRunner.run(this, "Suggesting product SKU",
                productService::suggestNextProductSku,
                skuField::setText,
                statusSink,
                onAuthLost);
    }

    public void registerProduct() {
        if (mutationInFlight) {
            return;
        }
        Product draft = captureDraftOnFx(null, "Registering product");
        if (draft == null) {
            return;
        }
        setMutationBusy(true);
        FxAsyncRunner.run(this, "Registering product",
                () -> productService.registerProduct(draft),
                saved -> {
                    selectedProduct = saved;
                    refreshData();
                },
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    public void updateProduct() {
        if (mutationInFlight || selectedProduct == null) {
            return;
        }
        Product draft = captureDraftOnFx(selectedProduct.getId(), "Updating product");
        if (draft == null) {
            return;
        }
        setMutationBusy(true);
        FxAsyncRunner.run(this, "Updating product",
                () -> productService.updateProduct(draft),
                saved -> {
                    selectedProduct = saved;
                    refreshData();
                },
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    public void applyStatusOnly() {
        if (mutationInFlight || selectedProduct == null) {
            return;
        }
        long id = selectedProduct.getId();
        ProductStatus next = statusCombo.getValue();
        setMutationBusy(true);
        FxAsyncRunner.run(this, "Updating product status",
                () -> productService.updateProductStatus(id, next),
                saved -> {
                    selectedProduct = saved;
                    refreshData();
                },
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    public void deleteProduct() {
        deleteProduct(true);
    }

    public void deleteProduct(boolean askConfirmation) {
        if (mutationInFlight || selectedProduct == null) {
            return;
        }
        long id = selectedProduct.getId();
        if (askConfirmation) {
            boolean confirmed = FxDialogs.confirmDelete(
                    FxAdminUi.windowOf(this),
                    "Confirm Product Deletion",
                    "Delete product '" + selectedProduct.getName() + "' (" + selectedProduct.getProductSku() + ")?\n"
                            + "(Blocked automatically if a digital identity or sales record exists.)",
                    "Delete Product");
            if (!confirmed || mutationInFlight) {
                return;
            }
        }
        setMutationBusy(true);
        FxAsyncRunner.run(this, "Deleting product",
                () -> {
                    productService.deleteProduct(id);
                    return Boolean.TRUE;
                },
                ok -> {
                    clearForm();
                    refreshData();
                },
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    private Product captureDraftOnFx(Long id, String actionLabel) {
        try {
            return buildDraft(id);
        } catch (RuntimeException ex) {
            if (statusSink != null) {
                statusSink.accept("Attention needed: " + actionLabel);
            }
            FxDialogs.handleError(FxAdminUi.windowOf(this), actionLabel, ex, onAuthLost);
            return null;
        }
    }

    private Product buildDraft(Long id) {
        MoneySantim price = MoneySantim.parseBoundedUnitPriceEtb(unitPriceField.getText());
        return new Product(
                id,
                skuField.getText(),
                nameField.getText(),
                FxAdminUi.selectedComboId(artisanCombo),
                FxAdminUi.selectedComboId(originCombo),
                materialsField.getText(),
                descArea.getText(),
                price,
                statusCombo.getValue(),
                null,
                null);
    }

    private record Snapshot(List<Product> products, List<Artisan> artisans, List<CraftOrigin> origins) {
    }
}
