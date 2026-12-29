package com.tibeb.ui.fx;

import com.tibeb.domain.ArchivalStatus;
import com.tibeb.domain.CraftCategory;
import com.tibeb.domain.CraftOrigin;
import com.tibeb.service.CraftCategoryService;
import com.tibeb.service.CraftOriginService;
import com.tibeb.service.MediaCatalogService;
import com.tibeb.ui.ComboItem;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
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

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Step 5: Functionalities #3 & #10 Craft Origins, Cultural Heritage, and Controlled Craft Categories in JavaFX 24.
 */
public final class OriginsAndCategoriesScreen extends BorderPane implements FxView {

    private final CraftOriginService originService;
    private final CraftCategoryService categoryService;
    private final Consumer<String> statusSink;
    private final Runnable onAuthLost;

    final TabPane tabs = new TabPane();

    // Craft Origins
    final TableView<CraftOrigin> originTable = new TableView<>();
    final TextField originNameField = new TextField();
    final TextField originRegionField = new TextField();
    final ComboBox<ComboItem<CraftCategory>> originCategoryCombo = new ComboBox<>();
    final TextArea originCulturalArea = new TextArea();
    final TextArea originTechniqueArea = new TextArea();
    final VBox originMediaPanel = FxMediaSupport.buildCompactContextMediaPanel("Regional Origin Heritage (Illustrative)", 96, 62);
    final Button originCreateButton = FxTheme.primaryButton("Create Origin");
    final Button originUpdateButton = FxTheme.goldButton("Save Changes");
    final Button originArchiveButton = FxTheme.secondaryButton("Archive");
    final Button originReactivateButton = FxTheme.secondaryButton("Reactivate");
    final Button originDeleteButton = FxTheme.dangerLinkButton("Delete");
    final Button originClearButton = FxTheme.secondaryButton("Clear");

    // Craft Categories
    final TableView<CraftCategory> categoryTable = new TableView<>();
    final TextField categoryNameField = new TextField();
    final TextArea categoryDescArea = new TextArea();
    final Button categoryAddButton = FxTheme.primaryButton("Add Category");
    final Button categoryRenameButton = FxTheme.goldButton("Rename / Update");
    final Button categoryArchiveButton = FxTheme.secondaryButton("Archive");
    final Button categoryReactivateButton = FxTheme.secondaryButton("Reactivate");
    final Button categoryClearButton = FxTheme.secondaryButton("Clear");

    private List<CraftOrigin> origins = List.of();
    private List<CraftCategory> categories = List.of();
    private CraftOrigin selectedOrigin;
    private CraftCategory selectedCategory;
    private boolean originMutationInFlight;
    private boolean categoryMutationInFlight;

    public OriginsAndCategoriesScreen(CraftOriginService originService,
                                      CraftCategoryService categoryService,
                                      Consumer<String> statusSink,
                                      Runnable onAuthLost) {
        this.originService = Objects.requireNonNull(originService, "originService");
        this.categoryService = Objects.requireNonNull(categoryService, "categoryService");
        this.statusSink = statusSink;
        this.onAuthLost = onAuthLost;

        getStyleClass().add("tibeb-page");
        setMinSize(0, 0);
        tabs.setMinSize(0, 0);

        HBox top = FxTheme.screenHeader(
                "የጥበብ መነሻ እና ምድቦች",
                "Craft Origins & Categories",
                "Functionalities #3 & #10 — Manage regional craft traditions and controlled craft category taxonomy",
                null);
        BorderPane.setMargin(top, new Insets(0, 0, 12, 0));
        setTop(top);

        Tab originTab = new Tab("Craft Origins (#3)", buildOriginPane());
        originTab.setClosable(false);
        Tab categoryTab = new Tab("Craft Categories (#10)", buildCategoryPane());
        categoryTab.setClosable(false);
        tabs.getTabs().addAll(originTab, categoryTab);
        setCenter(tabs);

        wireEvents();
        updateOriginButtons();
        updateCategoryButtons();
    }

    private javafx.scene.Node buildOriginPane() {
        originTable.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        FxAdminUi.installEmptyPlaceholder(originTable, "No craft origins yet",
                "Create a regional heritage origin on the right.", "weaving");

        TableColumn<CraftOrigin, Number> idCol = FxAdminUi.narrowColumn("ID", 54);
        idCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().getId()));
        TableColumn<CraftOrigin, String> nameCol = FxAdminUi.sizedColumn(new TableColumn<>("Origin Name"), 145, 175);
        nameCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getOriginName()));
        FxTheme.installEthiopicTextColumn(nameCol);
        TableColumn<CraftOrigin, String> regCol = FxAdminUi.sizedColumn(new TableColumn<>("Region"), 105, 120);
        regCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getRegion()));
        FxTheme.installEthiopicTextColumn(regCol);
        TableColumn<CraftOrigin, String> catCol = FxAdminUi.sizedColumn(new TableColumn<>("Craft Category"), 150, 175);
        catCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getCraftCategoryName()));
        FxTheme.installEthiopicTextColumn(catCol);
        FxFonts.installMixedComboCells(originCategoryCombo);
        TableColumn<CraftOrigin, String> stCol = FxAdminUi.sizedColumn(new TableColumn<>("Status"), 96, 108);
        stCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getStatus().name()));
        FxTheme.installStatusBadgeColumn(stCol);
        originTable.getColumns().addAll(List.of(idCol, nameCol, regCol, catCol, stCol));

        VBox listCard = FxTheme.card("Craft Origins", originTable);

        originCulturalArea.setPrefRowCount(4);
        originCulturalArea.setWrapText(true);
        originTechniqueArea.setPrefRowCount(4);
        originTechniqueArea.setWrapText(true);

        GridPane oForm = FxAdminUi.createFormGrid();
        int r = 0;
        FxAdminUi.addFormRow(oForm, r++, "Origin Name *:", originNameField);
        FxAdminUi.addFormRow(oForm, r++, "Region *:", originRegionField);
        FxAdminUi.addFormRow(oForm, r++, "Craft Category *:", originCategoryCombo);
        FxAdminUi.addFormRow(oForm, r++, "Cultural Background:", originCulturalArea);
        FxAdminUi.addFormRow(oForm, r, "Traditional Techniques:", originTechniqueArea);

        FlowPane btns = FxTheme.buttonRow(
                originCreateButton, originUpdateButton, originArchiveButton,
                originReactivateButton, originClearButton, originDeleteButton);
        VBox formBody = new VBox(8, originMediaPanel, FxAdminUi.wrapFormScroll(oForm), btns);
        VBox.setVgrow(formBody.getChildren().get(1), Priority.ALWAYS);
        VBox formCard = FxTheme.card("Origin & Cultural Background", formBody);
        formCard.setMinWidth(350);
        formCard.setPrefWidth(390);
        updateOriginMediaPreview();

        return FxAdminUi.splitWorkspace(listCard, formCard, 0.54);
    }

    private javafx.scene.Node buildCategoryPane() {
        categoryTable.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        FxAdminUi.installEmptyPlaceholder(categoryTable, "No categories yet",
                "Add controlled craft categories here.", "woodwork");

        TableColumn<CraftCategory, Number> idCol = FxAdminUi.narrowColumn("ID", 54);
        idCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().getId()));
        TableColumn<CraftCategory, String> nameCol = FxAdminUi.sizedColumn(new TableColumn<>("Category Name"), 165, 195);
        nameCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getName()));
        FxTheme.installEthiopicTextColumn(nameCol);
        TableColumn<CraftCategory, String> sysCol = FxAdminUi.narrowColumn("System", 76);
        sysCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().isSystemCategory() ? "Yes" : "No"));
        TableColumn<CraftCategory, String> stCol = FxAdminUi.sizedColumn(new TableColumn<>("Status"), 96, 108);
        stCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getStatus().name()));
        FxTheme.installStatusBadgeColumn(stCol);
        TableColumn<CraftCategory, String> descCol = FxAdminUi.sizedColumn(new TableColumn<>("Description"), 185, 250);
        descCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getDescription()));
        FxTheme.installEthiopicTextColumn(descCol);
        categoryTable.getColumns().addAll(List.of(idCol, nameCol, sysCol, stCol, descCol));

        VBox listCard = FxTheme.card("Controlled Craft Categories", categoryTable);

        categoryDescArea.setPrefRowCount(4);
        categoryDescArea.setWrapText(true);
        GridPane cForm = FxAdminUi.createFormGrid();
        FxAdminUi.addFormRow(cForm, 0, "Category Name *:", categoryNameField);
        FxAdminUi.addFormRow(cForm, 1, "Description:", categoryDescArea);

        FlowPane btns = FxTheme.buttonRow(
                categoryAddButton, categoryRenameButton, categoryArchiveButton,
                categoryReactivateButton, categoryClearButton);
        VBox formBody = new VBox(10, FxAdminUi.wrapFormScroll(cForm), btns);
        VBox.setVgrow(formBody.getChildren().getFirst(), Priority.ALWAYS);
        VBox formCard = FxTheme.card("Category Management", formBody);
        formCard.setMinWidth(340);
        formCard.setPrefWidth(380);

        return FxAdminUi.splitWorkspace(listCard, formCard, 0.56);
    }

    private void wireEvents() {
        originTable.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> onOriginSelected(n));
        categoryTable.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> onCategorySelected(n));

        originClearButton.setOnAction(e -> clearOriginForm());
        originCreateButton.setOnAction(e -> createOrigin());
        originUpdateButton.setOnAction(e -> updateOrigin());
        originArchiveButton.setOnAction(e -> toggleOriginArchive(true));
        originReactivateButton.setOnAction(e -> toggleOriginArchive(false));
        originDeleteButton.setOnAction(e -> deleteOrigin());

        categoryClearButton.setOnAction(e -> clearCategoryForm());
        categoryAddButton.setOnAction(e -> addCategory());
        categoryRenameButton.setOnAction(e -> renameCategory());
        categoryArchiveButton.setOnAction(e -> toggleCategoryArchive(true));
        categoryReactivateButton.setOnAction(e -> toggleCategoryArchive(false));
    }

    @Override
    public void refreshData() {
        FxAsyncRunner.run(this, "Loading origins and categories",
                () -> new Snapshot(originService.findAll(), categoryService.findAll()),
                snap -> {
                    this.origins = snap.origins() == null ? List.of() : List.copyOf(snap.origins());
                    this.categories = snap.categories() == null ? List.of() : List.copyOf(snap.categories());
                    populateCategories();
                    populateOrigins();
                },
                statusSink,
                onAuthLost);
    }

    private void populateCategories() {
        Long prevCatId = FxAdminUi.selectedComboId(originCategoryCombo);
        originCategoryCombo.getItems().clear();
        categoryTable.getItems().setAll(categories);
        for (CraftCategory c : categories) {
            String label = c.getName() + (c.getStatus() == ArchivalStatus.ARCHIVED ? " [ARCHIVED]" : "");
            originCategoryCombo.getItems().add(new ComboItem<>(c.getId(), label, c));
        }
        if (prevCatId != null) {
            FxAdminUi.selectComboById(originCategoryCombo, prevCatId);
        } else if (!originCategoryCombo.getItems().isEmpty()) {
            originCategoryCombo.getSelectionModel().selectFirst();
        }
        if (selectedCategory != null && selectedCategory.getId() != null) {
            for (CraftCategory c : categories) {
                if (selectedCategory.getId().equals(c.getId())) {
                    categoryTable.getSelectionModel().select(c);
                    break;
                }
            }
        }
    }

    private void populateOrigins() {
        originTable.getItems().setAll(origins);
        if (selectedOrigin != null && selectedOrigin.getId() != null) {
            for (CraftOrigin o : origins) {
                if (selectedOrigin.getId().equals(o.getId())) {
                    originTable.getSelectionModel().select(o);
                    break;
                }
            }
        }
    }

    private void onOriginSelected(CraftOrigin o) {
        if (o == null) {
            selectedOrigin = null;
            updateOriginButtons();
            return;
        }
        selectedOrigin = o;
        originNameField.setText(o.getOriginName());
        originRegionField.setText(o.getRegion());
        FxAdminUi.selectComboById(originCategoryCombo, o.getCraftCategoryId());
        originCulturalArea.setText(o.getCulturalBackground());
        originTechniqueArea.setText(o.getTraditionalTechniques());
        updateOriginButtons();
        updateOriginMediaPreview();
    }

    private void onCategorySelected(CraftCategory c) {
        if (c == null) {
            selectedCategory = null;
            updateCategoryButtons();
            return;
        }
        selectedCategory = c;
        categoryNameField.setText(c.getName());
        categoryDescArea.setText(c.getDescription());
        updateCategoryButtons();
    }

    private void setOriginMutationBusy(boolean busy) {
        this.originMutationInFlight = busy;
        updateOriginButtons();
    }

    private void updateOriginButtons() {
        boolean hasSel = !originMutationInFlight && selectedOrigin != null && selectedOrigin.getId() != null;
        originCreateButton.setDisable(originMutationInFlight);
        originUpdateButton.setDisable(!hasSel);
        originDeleteButton.setDisable(!hasSel);
        originArchiveButton.setDisable(!hasSel || selectedOrigin.getStatus() != ArchivalStatus.ACTIVE);
        originReactivateButton.setDisable(!hasSel || selectedOrigin.getStatus() != ArchivalStatus.ARCHIVED);
    }

    private void setCategoryMutationBusy(boolean busy) {
        this.categoryMutationInFlight = busy;
        updateCategoryButtons();
    }

    private void updateCategoryButtons() {
        boolean hasSel = !categoryMutationInFlight && selectedCategory != null && selectedCategory.getId() != null;
        categoryAddButton.setDisable(categoryMutationInFlight);
        categoryRenameButton.setDisable(!hasSel);
        categoryArchiveButton.setDisable(!hasSel || selectedCategory.getStatus() != ArchivalStatus.ACTIVE);
        categoryReactivateButton.setDisable(!hasSel || selectedCategory.getStatus() != ArchivalStatus.ARCHIVED);
    }

    public void clearOriginForm() {
        originTable.getSelectionModel().clearSelection();
        selectedOrigin = null;
        originNameField.clear();
        originRegionField.clear();
        if (!originCategoryCombo.getItems().isEmpty()) {
            originCategoryCombo.getSelectionModel().selectFirst();
        }
        originCulturalArea.clear();
        originTechniqueArea.clear();
        updateOriginButtons();
        updateOriginMediaPreview();
    }

    private void updateOriginMediaPreview() {
        ComboItem<CraftCategory> catSel = originCategoryCombo.getValue();
        String cat = catSel != null ? catSel.label() : "Traditional Weaving";
        String name = originNameField.getText();
        String reg = originRegionField.getText();
        String seed = selectedOrigin != null && selectedOrigin.getId() != null
                ? "org:" + selectedOrigin.getId()
                : "org:" + name + ":" + reg;
        FxMediaSupport.updateContextMediaPanel(
                originMediaPanel,
                MediaCatalogService.bundled().selectOriginMedia(name, reg, seed, FxMediaSupport.currentRotationEpoch()),
                cat,
                "Origin Ref.",
                "Regional emblem (landscape shown for Harar, Lalibela, Aksum, Dorze, Gondar / Amhara / Tigray)");
    }

    public void clearCategoryForm() {
        categoryTable.getSelectionModel().clearSelection();
        selectedCategory = null;
        categoryNameField.clear();
        categoryDescArea.clear();
        updateCategoryButtons();
    }

    public void createOrigin() {
        if (originMutationInFlight) {
            return;
        }
        CraftOrigin draft = buildOriginDraft(null, ArchivalStatus.ACTIVE);
        setOriginMutationBusy(true);
        FxAsyncRunner.run(this, "Creating craft origin",
                () -> originService.createOrigin(draft),
                saved -> {
                    selectedOrigin = saved;
                    refreshData();
                },
                statusSink,
                onAuthLost,
                () -> setOriginMutationBusy(false));
    }

    public void updateOrigin() {
        if (originMutationInFlight || selectedOrigin == null) {
            return;
        }
        CraftOrigin draft = buildOriginDraft(selectedOrigin.getId(), selectedOrigin.getStatus());
        setOriginMutationBusy(true);
        FxAsyncRunner.run(this, "Updating craft origin",
                () -> originService.updateOrigin(draft),
                saved -> {
                    selectedOrigin = saved;
                    refreshData();
                },
                statusSink,
                onAuthLost,
                () -> setOriginMutationBusy(false));
    }

    public void toggleOriginArchive(boolean archive) {
        if (originMutationInFlight || selectedOrigin == null) {
            return;
        }
        long id = selectedOrigin.getId();
        setOriginMutationBusy(true);
        FxAsyncRunner.run(this, archive ? "Archiving craft origin" : "Reactivating craft origin",
                () -> archive ? originService.archiveOrigin(id) : originService.reactivateOrigin(id),
                saved -> {
                    selectedOrigin = saved;
                    refreshData();
                },
                statusSink,
                onAuthLost,
                () -> setOriginMutationBusy(false));
    }

    public void deleteOrigin() {
        if (originMutationInFlight || selectedOrigin == null) {
            return;
        }
        long id = selectedOrigin.getId();
        boolean confirmed = FxDialogs.confirmDelete(
                FxAdminUi.windowOf(this),
                "Confirm Origin Deletion",
                "Delete craft origin '" + selectedOrigin.getOriginName() + "'?",
                "Delete Origin");
        if (!confirmed || originMutationInFlight) {
            return;
        }
        setOriginMutationBusy(true);
        FxAsyncRunner.run(this, "Deleting craft origin",
                () -> {
                    originService.deleteOrigin(id);
                    return Boolean.TRUE;
                },
                ok -> {
                    clearOriginForm();
                    refreshData();
                },
                statusSink,
                onAuthLost,
                () -> setOriginMutationBusy(false));
    }

    public void addCategory() {
        if (categoryMutationInFlight) {
            return;
        }
        String name = categoryNameField.getText();
        String desc = categoryDescArea.getText();
        setCategoryMutationBusy(true);
        FxAsyncRunner.run(this, "Adding craft category",
                () -> categoryService.addCategory(name, desc),
                saved -> {
                    selectedCategory = saved;
                    refreshData();
                },
                statusSink,
                onAuthLost,
                () -> setCategoryMutationBusy(false));
    }

    public void renameCategory() {
        if (categoryMutationInFlight || selectedCategory == null) {
            return;
        }
        long id = selectedCategory.getId();
        String name = categoryNameField.getText();
        String desc = categoryDescArea.getText();
        setCategoryMutationBusy(true);
        FxAsyncRunner.run(this, "Updating craft category",
                () -> categoryService.renameCategory(id, name, desc),
                saved -> {
                    selectedCategory = saved;
                    refreshData();
                },
                statusSink,
                onAuthLost,
                () -> setCategoryMutationBusy(false));
    }

    public void toggleCategoryArchive(boolean archive) {
        if (categoryMutationInFlight || selectedCategory == null) {
            return;
        }
        long id = selectedCategory.getId();
        setCategoryMutationBusy(true);
        FxAsyncRunner.run(this, archive ? "Archiving craft category" : "Reactivating craft category",
                () -> archive ? categoryService.archiveCategory(id) : categoryService.reactivateCategory(id),
                saved -> {
                    selectedCategory = saved;
                    refreshData();
                },
                statusSink,
                onAuthLost,
                () -> setCategoryMutationBusy(false));
    }

    private CraftOrigin buildOriginDraft(Long id, ArchivalStatus status) {
        return new CraftOrigin(
                id,
                originNameField.getText(),
                originRegionField.getText(),
                FxAdminUi.selectedComboId(originCategoryCombo),
                "",
                originCulturalArea.getText(),
                originTechniqueArea.getText(),
                status,
                null,
                null);
    }

    private record Snapshot(List<CraftOrigin> origins, List<CraftCategory> categories) {
    }
}
