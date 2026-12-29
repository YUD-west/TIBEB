package com.tibeb.ui.fx;

import com.tibeb.domain.Artisan;
import com.tibeb.domain.CatalogueFilter;
import com.tibeb.domain.CatalogueItemView;
import com.tibeb.domain.CraftCategory;
import com.tibeb.domain.CraftOrigin;
import com.tibeb.domain.ProductStatus;
import com.tibeb.service.CatalogueService;
import com.tibeb.service.MediaAssetRecord;
import com.tibeb.service.MediaCatalogService;
import com.tibeb.ui.ComboItem;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.LongConsumer;

/**
 * Step 3: Functionality #8 Visitor & Admin Product Catalogue & Search in JavaFX 24.
 * Provides card grid and full 11-column table toggle while preserving all filters and async queries.
 */
public final class CatalogueScreen extends BorderPane implements FxView {

    private final CatalogueService catalogueService;
    private final Consumer<String> statusSink;
    private final LongConsumer openStoryCallback;

    final TextField keywordField = new TextField();
    final TextField regionField = new TextField();
    final ComboBox<ComboItem<CraftCategory>> categoryCombo = new ComboBox<>();
    final ComboBox<ComboItem<CraftOrigin>> originCombo = new ComboBox<>();
    final ComboBox<ComboItem<Artisan>> artisanCombo = new ComboBox<>();
    final ComboBox<ComboItem<ProductStatus>> statusCombo = new ComboBox<>();

    final Button searchButton = FxTheme.primaryButton("Search Catalogue");
    final Button clearButton = FxTheme.secondaryButton("Clear Filters");
    final Button openStoryButton = FxTheme.goldButton("Open Product Story & Passport (#7)");

    final ToggleButton cardsToggle = new ToggleButton("Cards");
    final ToggleButton tableToggle = new ToggleButton("Full Table");
    final Button refreshVisualsButton = FxTheme.secondaryButton("Next Visuals");
    final FlowPane craftChipsRow = new FlowPane(8, 8);

    final FlowPane cardsGrid = new FlowPane(16, 16);
    final ScrollPane cardsScroll = new ScrollPane(cardsGrid);
    final TableView<CatalogueItemView> table = new TableView<>();
    final VBox emptyStateBox = new VBox(10);
    final StackPane resultsHost = new StackPane();
    final Label countLabel = new Label("Showing 0 product(s)");

    private List<CatalogueItemView> currentRows = List.of();
    private CatalogueItemView selectedItem;
    private long searchGeneration;
    private boolean syncingCategoryUi;

    public CatalogueScreen(CatalogueService catalogueService,
                           Consumer<String> statusSink,
                           LongConsumer openStoryCallback) {
        this.catalogueService = Objects.requireNonNull(catalogueService, "catalogueService");
        this.statusSink = statusSink;
        this.openStoryCallback = openStoryCallback;

        getStyleClass().add("tibeb-page");
        setMinSize(0, 0);

        // Header + Cards/Table toggle
        ToggleGroup viewGroup = new ToggleGroup();
        cardsToggle.setToggleGroup(viewGroup);
        tableToggle.setToggleGroup(viewGroup);
        cardsToggle.getStyleClass().add("tibeb-toggle-pill");
        tableToggle.getStyleClass().add("tibeb-toggle-pill");
        cardsToggle.setSelected(true);
        viewGroup.selectedToggleProperty().addListener((obs, oldT, newT) -> {
            if (newT == null && oldT != null) {
                oldT.setSelected(true);
                return;
            }
            syncResultsVisibility();
        });
        refreshVisualsButton.setOnAction(e -> {
            FxMediaSupport.advanceRotationEpoch();
            rebuildCards();
        });
        FlowPane viewModeRow = FxTheme.buttonRow(cardsToggle, tableToggle, refreshVisualsButton);

        HBox header = FxTheme.screenHeader(
                "በእጅ የተሠራ",
                "Made by hand — Product Catalogue",
                "Functionality #8 — Browse offline heritage crafts by keyword, category, origin, region, artisan, or status",
                viewModeRow);

        // Full Filters Card
        GridPane filterGrid = new GridPane();
        filterGrid.setHgap(10);
        filterGrid.setVgap(6);
        for (int i = 0; i < 3; i++) {
            javafx.scene.layout.ColumnConstraints labelCol = new javafx.scene.layout.ColumnConstraints();
            labelCol.setMinWidth(Region.USE_PREF_SIZE);
            labelCol.setPrefWidth(Region.USE_COMPUTED_SIZE);
            labelCol.setHgrow(Priority.NEVER);
            javafx.scene.layout.ColumnConstraints fieldCol = new javafx.scene.layout.ColumnConstraints();
            fieldCol.setMinWidth(120);
            fieldCol.setPrefWidth(180);
            fieldCol.setHgrow(Priority.ALWAYS);
            filterGrid.getColumnConstraints().addAll(labelCol, fieldCol);
        }

        keywordField.setPromptText("Search craft, artisan or origin");
        keywordField.setPrefWidth(160);
        keywordField.setMinWidth(110);
        FxFonts.installEthiopicInputSupport(keywordField);
        regionField.setPromptText("Region");
        regionField.setPrefWidth(130);
        regionField.setMinWidth(100);
        FxFonts.installEthiopicInputSupport(regionField);

        FxFonts.installMixedComboCells(categoryCombo);
        FxFonts.installMixedComboCells(originCombo);
        FxFonts.installMixedComboCells(artisanCombo);

        statusCombo.getItems().add(new ComboItem<>(null, "All Statuses", null));
        for (ProductStatus st : ProductStatus.values()) {
            statusCombo.getItems().add(new ComboItem<>(null, st.name(), st));
        }
        statusCombo.getSelectionModel().selectFirst();

        categoryCombo.setMinWidth(120);
        categoryCombo.setMaxWidth(Double.MAX_VALUE);
        originCombo.setMinWidth(120);
        originCombo.setMaxWidth(Double.MAX_VALUE);
        artisanCombo.setMinWidth(120);
        artisanCombo.setMaxWidth(Double.MAX_VALUE);
        statusCombo.setMinWidth(120);
        statusCombo.setMaxWidth(Double.MAX_VALUE);

        addFilterCell(filterGrid, 0, 0, "Keyword:", keywordField);
        addFilterCell(filterGrid, 2, 0, "Region:", regionField);
        addFilterCell(filterGrid, 4, 0, "Status:", statusCombo);
        addFilterCell(filterGrid, 0, 1, "Category:", categoryCombo);
        addFilterCell(filterGrid, 2, 1, "Origin:", originCombo);
        addFilterCell(filterGrid, 4, 1, "Artisan:", artisanCombo);

        FlowPane filterActions = FxTheme.buttonRow(clearButton, searchButton);
        filterActions.setAlignment(Pos.CENTER_RIGHT);

        craftChipsRow.setVgap(5);
        VBox filterBody = new VBox(8, craftChipsRow, filterGrid, filterActions);
        VBox filterCard = FxTheme.card("Search & Craft Filters", filterBody);

        // Results: Cards Grid + Full 11-column Table + Empty State
        cardsGrid.setPadding(new Insets(4));
        cardsScroll.setFitToWidth(true);
        cardsScroll.setMinHeight(315);
        cardsScroll.setPrefHeight(340);
        cardsScroll.getStyleClass().add("tibeb-scroll-light");
        cardsScroll.setStyle("-fx-background-color: transparent; -fx-border-color: transparent;");

        buildFullTable();
        table.setMinHeight(270);
        table.setPrefHeight(310);
        buildEmptyState();
        emptyStateBox.setMinHeight(240);

        resultsHost.getChildren().addAll(cardsScroll, table, emptyStateBox);

        HBox toolbarFooter = new HBox(12);
        toolbarFooter.setAlignment(Pos.CENTER_LEFT);
        countLabel.getStyleClass().add("tibeb-subtitle");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        openStoryButton.setDisable(true);
        FlowPane storyBtnRow = FxTheme.buttonRow(openStoryButton);
        toolbarFooter.getChildren().addAll(countLabel, spacer, storyBtnRow);

        VBox resultsCard = FxTheme.card("Catalogue Results", resultsHost);
        resultsCard.setMinHeight(395);
        VBox.setVgrow(resultsHost, Priority.ALWAYS);
        resultsCard.getChildren().add(toolbarFooter);

        // Quote footer strip matching Catalogue.png
        HBox quoteBanner = new HBox();
        quoteBanner.getStyleClass().add("tibeb-quote-banner");
        quoteBanner.setAlignment(Pos.CENTER_LEFT);
        Label quoteText = new Label("“Every craft holds the rhythm of its loom, kiln, and region.” — TIBEB Heritage Archive");
        quoteText.getStyleClass().add("tibeb-quote-text");
        quoteBanner.getChildren().add(quoteText);

        VBox pageBody = new VBox(10, header, filterCard, resultsCard, quoteBanner);
        VBox.setVgrow(resultsCard, Priority.ALWAYS);
        ScrollPane pageScroll = FxAdminUi.wrapFormScroll(pageBody);
        pageScroll.setPadding(Insets.EMPTY);
        setCenter(pageScroll);

        wireEvents();
        syncResultsVisibility();
    }

    private void buildFullTable() {
        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);

        TableColumn<CatalogueItemView, Number> idCol = FxAdminUi.narrowColumn("ID", 52);
        idCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().productId()));

        TableColumn<CatalogueItemView, String> skuCol = FxAdminUi.sizedColumn(new TableColumn<>("SKU"), 115, 130);
        skuCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().productSku()));

        TableColumn<CatalogueItemView, String> nameCol = FxAdminUi.sizedColumn(new TableColumn<>("Product Name"), 175, 210);
        nameCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().productName()));
        FxTheme.installEthiopicTextColumn(nameCol);

        TableColumn<CatalogueItemView, String> catCol = FxAdminUi.sizedColumn(new TableColumn<>("Category"), 145, 175);
        catCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().craftCategoryName()));
        FxTheme.installEthiopicTextColumn(catCol);

        TableColumn<CatalogueItemView, String> orgCol = FxAdminUi.sizedColumn(new TableColumn<>("Origin"), 135, 160);
        orgCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().originName()));
        FxTheme.installEthiopicTextColumn(orgCol);

        TableColumn<CatalogueItemView, String> regCol = FxAdminUi.sizedColumn(new TableColumn<>("Region"), 105, 120);
        regCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().originRegion()));
        FxTheme.installEthiopicTextColumn(regCol);

        TableColumn<CatalogueItemView, String> artCol = FxAdminUi.sizedColumn(new TableColumn<>("Artisan"), 160, 185);
        artCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().artisanName()));
        FxTheme.installEthiopicTextColumn(artCol);

        TableColumn<CatalogueItemView, String> priceCol = FxAdminUi.sizedColumn(new TableColumn<>("Unit Price"), 96, 110);
        priceCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().unitPrice().toEtbFormatted()));

        TableColumn<CatalogueItemView, String> statusCol = FxAdminUi.sizedColumn(new TableColumn<>("Status"), 96, 108);
        statusCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().productStatus().name()));
        FxTheme.installStatusBadgeColumn(statusCol);

        TableColumn<CatalogueItemView, String> passportCol = FxAdminUi.sizedColumn(new TableColumn<>("Passport Code"), 138, 154);
        passportCol.setCellValueFactory(c -> {
            String code = c.getValue().passportCode();
            return new ReadOnlyStringWrapper(code == null || code.isBlank() ? "Not Issued" : code);
        });

        TableColumn<CatalogueItemView, String> idStatusCol = FxAdminUi.sizedColumn(new TableColumn<>("Identity Status"), 112, 124);
        idStatusCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(
                c.getValue().identityStatus() == null ? "NONE" : c.getValue().identityStatus().name()));
        FxTheme.installStatusBadgeColumn(idStatusCol);

        table.getColumns().addAll(List.of(
                idCol, skuCol, nameCol, catCol, orgCol, regCol, artCol, priceCol, statusCol, passportCol, idStatusCol));

        table.getSelectionModel().selectedItemProperty().addListener((obs, oldV, newV) -> {
            selectedItem = newV;
            openStoryButton.setDisable(newV == null);
            renderCardSelectionStyles();
        });

        table.setRowFactory(tv -> {
            TableRow<CatalogueItemView> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) {
                    openStoryFor(row.getItem());
                }
            });
            return row;
        });
    }

    private void buildEmptyState() {
        emptyStateBox.setAlignment(Pos.CENTER);
        emptyStateBox.setPadding(new Insets(28));
        Label title = new Label("No crafts found matching current filters");
        title.getStyleClass().add("tibeb-section-title");
        Label sub = new Label("Clear filters or add artisan products to explore craft stories.");
        sub.getStyleClass().add("tibeb-subtitle");
        Button resetBtn = FxTheme.secondaryButton("Reset All Filters");
        resetBtn.setOnAction(e -> clearAllFilters());
        emptyStateBox.getChildren().addAll(
                TibebVectorArt.mesobBasket(112, 96, true),
                title,
                sub,
                FxTheme.buttonRow(resetBtn));
    }

    private void wireEvents() {
        searchButton.setOnAction(e -> executeSearch());
        keywordField.setOnAction(e -> executeSearch());
        regionField.setOnAction(e -> executeSearch());
        clearButton.setOnAction(e -> clearAllFilters());
        openStoryButton.setOnAction(e -> {
            if (selectedItem != null) {
                openStoryFor(selectedItem);
            }
        });
        categoryCombo.setOnAction(e -> {
            if (!syncingCategoryUi) {
                syncCategoryChipsSelection();
            }
        });
    }

    private void clearAllFilters() {
        keywordField.clear();
        regionField.clear();
        syncingCategoryUi = true;
        try {
            if (!categoryCombo.getItems().isEmpty()) categoryCombo.getSelectionModel().selectFirst();
        } finally {
            syncingCategoryUi = false;
        }
        if (!originCombo.getItems().isEmpty()) originCombo.getSelectionModel().selectFirst();
        if (!artisanCombo.getItems().isEmpty()) artisanCombo.getSelectionModel().selectFirst();
        if (!statusCombo.getItems().isEmpty()) statusCombo.getSelectionModel().selectFirst();
        syncCategoryChipsSelection();
        executeSearch();
    }

    @Override
    public void refreshData() {
        long gen = ++searchGeneration;
        CatalogueFilter filter = buildFilter();
        FxAsyncRunner.run(this, "Loading catalogue filters & results",
                () -> new FilterSnapshot(
                        catalogueService.listActiveCategories(),
                        catalogueService.listSelectableOrigins(),
                        catalogueService.listActiveArtisans(),
                        catalogueService.search(filter)),
                snap -> {
                    if (gen != searchGeneration) {
                        return;
                    }
                    populateFilters(snap);
                    applyRows(snap.rows());
                },
                statusSink,
                null);
    }

    public void searchForKeyword(String keyword) {
        keywordField.setText(keyword == null ? "" : keyword.trim());
        regionField.clear();
        syncingCategoryUi = true;
        try {
            if (!categoryCombo.getItems().isEmpty()) categoryCombo.getSelectionModel().selectFirst();
        } finally {
            syncingCategoryUi = false;
        }
        if (!originCombo.getItems().isEmpty()) originCombo.getSelectionModel().selectFirst();
        if (!artisanCombo.getItems().isEmpty()) artisanCombo.getSelectionModel().selectFirst();
        if (!statusCombo.getItems().isEmpty()) statusCombo.getSelectionModel().selectFirst();
        syncCategoryChipsSelection();
        refreshData();
    }

    public void executeSearch() {
        long gen = ++searchGeneration;
        CatalogueFilter filter = buildFilter();
        FxAsyncRunner.run(this, "Searching catalogue",
                () -> catalogueService.search(filter),
                rows -> {
                    if (gen != searchGeneration) {
                        return;
                    }
                    applyRows(rows);
                },
                statusSink,
                null);
    }

    CatalogueFilter buildFilter() {
        ComboItem<CraftCategory> cat = categoryCombo.getValue();
        ComboItem<CraftOrigin> org = originCombo.getValue();
        ComboItem<Artisan> art = artisanCombo.getValue();
        ComboItem<ProductStatus> st = statusCombo.getValue();
        return new CatalogueFilter(
                keywordField.getText(),
                cat != null ? cat.id() : null,
                org != null ? org.id() : null,
                regionField.getText(),
                art != null ? art.id() : null,
                st != null ? st.value() : null);
    }

    private void populateFilters(FilterSnapshot snap) {
        syncingCategoryUi = true;
        try {
            Long prevCat = getSelectedId(categoryCombo);
            categoryCombo.getItems().clear();
            categoryCombo.getItems().add(new ComboItem<>(null, "All Active Categories", null));
            for (CraftCategory c : snap.categories()) {
                categoryCombo.getItems().add(new ComboItem<>(c.getId(), c.getName(), c));
            }
            restoreComboById(categoryCombo, prevCat);

            rebuildCraftChips(snap.categories());
        } finally {
            syncingCategoryUi = false;
        }

        Long prevOrg = getSelectedId(originCombo);
        originCombo.getItems().clear();
        originCombo.getItems().add(new ComboItem<>(null, "All Active Origins", null));
        for (CraftOrigin o : snap.origins()) {
            originCombo.getItems().add(new ComboItem<>(o.getId(), o.getOriginName() + " (" + o.getRegion() + ")", o));
        }
        restoreComboById(originCombo, prevOrg);

        Long prevArt = getSelectedId(artisanCombo);
        artisanCombo.getItems().clear();
        artisanCombo.getItems().add(new ComboItem<>(null, "All Active Artisans", null));
        for (Artisan a : snap.artisans()) {
            artisanCombo.getItems().add(new ComboItem<>(a.getId(), a.getFullName() + " (" + a.getArtisanCode() + ")", a));
        }
        restoreComboById(artisanCombo, prevArt);
    }

    private void rebuildCraftChips(List<CraftCategory> categories) {
        craftChipsRow.getChildren().clear();
        addChipButton(null, "All crafts");
        for (CraftCategory cat : categories) {
            addChipButton(cat.getId(), cat.getName());
        }
        syncCategoryChipsSelection();
    }

    private void addChipButton(Long categoryId, String label) {
        Button chip = new Button();
        chip.getStyleClass().add("tibeb-chip");
        chip.setUserData(categoryId);
        FxFonts.applyMixedText(chip, label, 12.5, javafx.scene.paint.Color.web("#3B2218"), true, false, false);
        chip.setOnAction(e -> {
            syncingCategoryUi = true;
            try {
                restoreComboById(categoryCombo, categoryId);
                syncCategoryChipsSelection();
            } finally {
                syncingCategoryUi = false;
            }
            executeSearch();
        });
        craftChipsRow.getChildren().add(chip);
    }

    private void syncCategoryChipsSelection() {
        Long activeCat = getSelectedId(categoryCombo);
        for (var node : craftChipsRow.getChildren()) {
            if (node instanceof Button chip) {
                Object chipId = chip.getUserData();
                boolean active = Objects.equals(activeCat, chipId);
                chip.getStyleClass().remove("tibeb-chip-active");
                if (active) {
                    chip.getStyleClass().add("tibeb-chip-active");
                }
                FxFonts.applyMixedText(chip, chip.getText(), 12.5,
                        javafx.scene.paint.Color.web(active ? "#FBF4E8" : "#3B2218"), true, false, false);
            }
        }
    }

    private void applyRows(List<CatalogueItemView> rows) {
        this.currentRows = rows == null ? List.of() : List.copyOf(rows);
        this.selectedItem = null;
        openStoryButton.setDisable(true);

        table.getItems().setAll(this.currentRows);
        rebuildCards();
        countLabel.setText("Showing " + this.currentRows.size() + " product(s)");
        syncResultsVisibility();
    }

    private void rebuildCards() {
        cardsGrid.getChildren().clear();
        for (CatalogueItemView item : currentRows) {
            VBox card = new VBox(8);
            card.getStyleClass().add("tibeb-product-card");
            card.setPrefWidth(248);
            card.setMinWidth(230);
            card.setMaxWidth(266);
            card.setUserData(item);

            StackPane artBanner = new StackPane();
            artBanner.getStyleClass().add("tibeb-product-card-art");
            artBanner.setPrefSize(224, 104);
            artBanner.setMaxWidth(Double.MAX_VALUE);
            Region mediaSlot = new Region();
            mediaSlot.getProperties().put("tibeb.mediaLayer", Boolean.TRUE);
            Label stBadge = FxTheme.statusBadge(item.productStatus().name());
            StackPane.setAlignment(stBadge, Pos.TOP_RIGHT);
            StackPane.setMargin(stBadge, new Insets(6));
            artBanner.getChildren().addAll(mediaSlot, stBadge);

            Optional<MediaAssetRecord> craftMedia = MediaCatalogService.bundled().selectCraftMedia(
                    item.craftCategoryName(),
                    item.productName(),
                    item.originName() + " " + item.originRegion(),
                    "prod:" + item.productSku(),
                    FxMediaSupport.currentRotationEpoch());
            FxMediaSupport.loadCraftMedia(
                    artBanner,
                    craftMedia,
                    item.craftCategoryName(),
                    224,
                    104,
                    false,
                    craftMedia.isPresent() ? "Category Ref." : null,
                    null);

            VBox info = new VBox(4);
            info.setPadding(new Insets(4, 12, 12, 12));

            Label metaTop = new Label();
            metaTop.getStyleClass().add("tibeb-subtitle");
            FxFonts.applyMixedText(metaTop, item.craftCategoryName() + " · " + item.originName(),
                    12.5, javafx.scene.paint.Color.web("#6B574A"), false, false, true);

            Label title = new Label();
            title.getStyleClass().add("tibeb-product-title");
            title.setWrapText(true);
            FxFonts.applyMixedText(title, item.productName(),
                    18.0, javafx.scene.paint.Color.web("#1F120C"), true, true, true);

            Label maker = new Label();
            maker.getStyleClass().add("tibeb-subtitle");
            maker.setWrapText(true);
            FxFonts.applyMixedText(maker, "By " + item.artisanName() + " · " + item.productSku(),
                    12.5, javafx.scene.paint.Color.web("#6B574A"), false, false, true);

            HBox bottom = new HBox(8);
            bottom.setAlignment(Pos.CENTER_LEFT);
            bottom.setPadding(new Insets(6, 0, 0, 0));
            Label price = new Label(item.unitPrice().toEtbFormatted());
            price.getStyleClass().add("tibeb-product-price");
            Region push = new Region();
            HBox.setHgrow(push, Priority.ALWAYS);
            Button readStory = FxTheme.quietButton("Read story →");
            readStory.setOnAction(e -> openStoryFor(item));
            bottom.getChildren().addAll(price, push, readStory);

            info.getChildren().addAll(metaTop, title, maker, bottom);
            card.getChildren().addAll(artBanner, info);

            card.setOnMouseClicked(e -> {
                selectedItem = item;
                table.getSelectionModel().select(item);
                openStoryButton.setDisable(false);
                renderCardSelectionStyles();
                if (e.getClickCount() == 2) {
                    openStoryFor(item);
                }
            });

            cardsGrid.getChildren().add(card);
        }
    }

    private void renderCardSelectionStyles() {
        for (var n : cardsGrid.getChildren()) {
            if (n instanceof VBox card && card.getUserData() instanceof CatalogueItemView item) {
                card.getStyleClass().remove("tibeb-product-card-selected");
                if (selectedItem != null && item.productId() == selectedItem.productId()) {
                    card.getStyleClass().add("tibeb-product-card-selected");
                }
            }
        }
    }

    private void syncResultsVisibility() {
        boolean empty = currentRows.isEmpty();
        boolean tableMode = tableToggle.isSelected();

        setNodeVisible(emptyStateBox, empty);
        setNodeVisible(cardsScroll, !empty && !tableMode);
        setNodeVisible(table, !empty && tableMode);
    }

    private void openStoryFor(CatalogueItemView item) {
        if (item != null && openStoryCallback != null) {
            openStoryCallback.accept(item.productId());
        }
    }

    private static void setNodeVisible(Region node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    private static <T> Long getSelectedId(ComboBox<ComboItem<T>> combo) {
        ComboItem<T> selected = combo.getValue();
        return selected != null ? selected.id() : null;
    }

    private static <T> void restoreComboById(ComboBox<ComboItem<T>> combo, Long id) {
        if (id == null) {
            if (!combo.getItems().isEmpty()) {
                combo.getSelectionModel().selectFirst();
            }
            return;
        }
        for (ComboItem<T> item : combo.getItems()) {
            if (id.equals(item.id())) {
                combo.setValue(item);
                return;
            }
        }
        if (!combo.getItems().isEmpty()) {
            combo.getSelectionModel().selectFirst();
        }
    }

    private static void addFilterCell(GridPane grid, int col, int row, String labelText, Region control) {
        Label lbl = new Label(labelText);
        lbl.setStyle("-fx-font-weight: bold; -fx-text-fill: #3B2218;");
        lbl.setMinWidth(Region.USE_PREF_SIZE);
        lbl.setPrefWidth(Region.USE_COMPUTED_SIZE);
        grid.add(lbl, col, row);
        GridPane.setHgrow(control, Priority.ALWAYS);
        grid.add(control, col + 1, row);
    }

    private record FilterSnapshot(
            List<CraftCategory> categories,
            List<CraftOrigin> origins,
            List<Artisan> artisans,
            List<CatalogueItemView> rows) {
    }
}
