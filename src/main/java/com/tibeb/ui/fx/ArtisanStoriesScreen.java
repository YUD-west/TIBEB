package com.tibeb.ui.fx;

import com.tibeb.domain.Artisan;
import com.tibeb.domain.ArtisanStory;
import com.tibeb.domain.Product;
import com.tibeb.domain.StoryType;
import com.tibeb.service.ArtisanService;
import com.tibeb.service.ArtisanStoryService;
import com.tibeb.service.ProductService;
import com.tibeb.ui.ComboItem;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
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
 * Step 5: Functionality #4 Administrator Artisan Story Management in JavaFX 24.
 */
public final class ArtisanStoriesScreen extends BorderPane implements FxView {

    private final ArtisanStoryService storyService;
    private final ArtisanService artisanService;
    private final ProductService productService;
    private final Consumer<String> statusSink;
    private final Runnable onAuthLost;

    final ComboBox<ComboItem<Artisan>> filterArtisanCombo = new ComboBox<>();
    final TableView<ArtisanStory> table = new TableView<>();

    final ComboBox<ComboItem<Artisan>> artisanCombo = new ComboBox<>();
    final ComboBox<ComboItem<Product>> productCombo = new ComboBox<>();
    final TextField titleField = new TextField();
    final ComboBox<StoryType> storyTypeCombo = new ComboBox<>();
    final TextArea narrativeArea = new TextArea();

    final Button createButton = FxTheme.primaryButton("Create Story");
    final Button updateButton = FxTheme.goldButton("Save Changes");
    final Button deleteButton = FxTheme.dangerLinkButton("Delete");
    final Button clearButton = FxTheme.secondaryButton("Clear");

    private List<Product> products = List.of();
    private Map<Long, Artisan> artisanMap = Map.of();
    private Map<Long, Product> productMap = Map.of();
    private List<ArtisanStory> stories = List.of();
    private ArtisanStory selectedStory;
    private boolean mutationInFlight;
    private boolean refreshingUi;

    public ArtisanStoriesScreen(ArtisanStoryService storyService,
                                ArtisanService artisanService,
                                ProductService productService,
                                Consumer<String> statusSink,
                                Runnable onAuthLost) {
        this.storyService = Objects.requireNonNull(storyService, "storyService");
        this.artisanService = Objects.requireNonNull(artisanService, "artisanService");
        this.productService = Objects.requireNonNull(productService, "productService");
        this.statusSink = statusSink;
        this.onAuthLost = onAuthLost;

        getStyleClass().add("tibeb-page");
        setMinSize(0, 0);
        FxFonts.installMixedComboCells(filterArtisanCombo);
        FxFonts.installMixedComboCells(artisanCombo);
        FxFonts.installMixedComboCells(productCombo);

        Label scopeLbl = new Label("Artisan Scope:");
        scopeLbl.setStyle("-fx-font-weight: 600;");
        scopeLbl.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        filterArtisanCombo.setMaxWidth(260);
        HBox filterBar = new HBox(8, scopeLbl, filterArtisanCombo);
        filterBar.setAlignment(Pos.CENTER_RIGHT);

        HBox top = FxTheme.screenHeader(
                "የጥበብ ታሪኮች",
                "Artisan Stories",
                "Functionality #4 — Author craft background, technique, and heritage stories per artisan or product",
                filterBar);
        BorderPane.setMargin(top, new Insets(0, 0, 12, 0));
        setTop(top);

        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        FxAdminUi.installEmptyPlaceholder(table, "No stories for selected artisan",
                "Author craft techniques or heritage narratives on the right.", "weaving");

        TableColumn<ArtisanStory, Number> idCol = FxAdminUi.narrowColumn("ID", 54);
        idCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().getId()));
        TableColumn<ArtisanStory, String> titleCol = FxAdminUi.sizedColumn(new TableColumn<>("Title"), 165, 200);
        titleCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getTitle()));
        FxTheme.installEthiopicTextColumn(titleCol);
        TableColumn<ArtisanStory, String> typeCol = FxAdminUi.sizedColumn(new TableColumn<>("Type"), 92, 108);
        typeCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getStoryType().name()));
        TableColumn<ArtisanStory, String> artCol = FxAdminUi.sizedColumn(new TableColumn<>("Artisan"), 155, 185);
        artCol.setCellValueFactory(c -> {
            Artisan a = artisanMap.get(c.getValue().getArtisanId());
            return new ReadOnlyStringWrapper(a != null ? a.getFullName() : "#" + c.getValue().getArtisanId());
        });
        FxTheme.installEthiopicTextColumn(artCol);
        TableColumn<ArtisanStory, String> prodCol = FxAdminUi.sizedColumn(new TableColumn<>("Linked Product"), 165, 195);
        prodCol.setCellValueFactory(c -> {
            Long pid = c.getValue().getProductId();
            Product p = pid != null ? productMap.get(pid) : null;
            return new ReadOnlyStringWrapper(p != null
                    ? p.getName() + " (" + p.getProductSku() + ")"
                    : "General Artisan Story");
        });
        FxTheme.installEthiopicTextColumn(prodCol);
        TableColumn<ArtisanStory, String> excCol = FxAdminUi.sizedColumn(new TableColumn<>("Excerpt"), 185, 230);
        excCol.setCellValueFactory(c -> {
            String n = c.getValue().getNarrative();
            return new ReadOnlyStringWrapper(n.length() > 60 ? n.substring(0, 57) + "..." : n);
        });
        FxTheme.installEthiopicTextColumn(excCol);
        table.getColumns().addAll(List.of(idCol, titleCol, typeCol, artCol, prodCol, excCol));

        VBox listCard = FxTheme.card("Story Records", table);

        storyTypeCombo.getItems().addAll(StoryType.values());
        storyTypeCombo.setValue(StoryType.HERITAGE);
        narrativeArea.setPrefRowCount(6);
        narrativeArea.setWrapText(true);

        GridPane form = FxAdminUi.createFormGrid();
        int r = 0;
        FxAdminUi.addFormRow(form, r++, "Artisan *:", artisanCombo);
        FxAdminUi.addFormRow(form, r++, "Linked Product:", productCombo);
        FxAdminUi.addFormRow(form, r++, "Story Title *:", titleField);
        FxAdminUi.addFormRow(form, r++, "Story Type *:", storyTypeCombo);
        FxAdminUi.addFormRow(form, r, "Narrative *:", narrativeArea);

        FlowPane btns = FxTheme.buttonRow(createButton, updateButton, clearButton, deleteButton);

        VBox formBody = new VBox(10, FxAdminUi.wrapFormScroll(form), btns);
        VBox.setVgrow(formBody.getChildren().getFirst(), Priority.ALWAYS);
        VBox formCard = FxTheme.card("Story Editor", formBody);
        formCard.setMinWidth(350);
        formCard.setPrefWidth(400);

        setCenter(FxAdminUi.splitWorkspace(listCard, formCard, 0.54));

        wireEvents();
        updateButtons();
    }

    private void wireEvents() {
        filterArtisanCombo.setOnAction(e -> {
            if (!refreshingUi) {
                loadStoriesForSelectedFilter();
            }
        });
        artisanCombo.setOnAction(e -> {
            if (!refreshingUi) {
                populateProductsForFormArtisan();
            }
        });
        table.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> onRowSelected(n));
        clearButton.setOnAction(e -> clearForm());
        createButton.setOnAction(e -> createStory());
        updateButton.setOnAction(e -> updateStory());
        deleteButton.setOnAction(e -> deleteStory());
    }

    @Override
    public void refreshData() {
        FxAsyncRunner.run(this, "Loading artisan stories",
                () -> new Snapshot(artisanService.findAll(), productService.findAll()),
                snap -> {
                    this.products = snap.products() == null ? List.of() : List.copyOf(snap.products());
                    Map<Long, Artisan> am = new HashMap<>();
                    Map<Long, Product> pm = new HashMap<>();

                    Long prevFilterArtisan = FxAdminUi.selectedComboId(filterArtisanCombo);
                    Long prevFormArtisan = FxAdminUi.selectedComboId(artisanCombo);
                    refreshingUi = true;
                    try {
                        filterArtisanCombo.getItems().clear();
                        artisanCombo.getItems().clear();
                        for (Artisan a : snap.artisans()) {
                            am.put(a.getId(), a);
                            String label = a.getFullName() + " (" + a.getArtisanCode() + ")";
                            filterArtisanCombo.getItems().add(new ComboItem<>(a.getId(), label, a));
                            artisanCombo.getItems().add(new ComboItem<>(a.getId(), label, a));
                        }
                        for (Product p : products) {
                            pm.put(p.getId(), p);
                        }
                        this.artisanMap = am;
                        this.productMap = pm;

                        if (prevFilterArtisan != null) {
                            FxAdminUi.selectComboById(filterArtisanCombo, prevFilterArtisan);
                        } else if (!filterArtisanCombo.getItems().isEmpty()) {
                            filterArtisanCombo.getSelectionModel().selectFirst();
                        }
                        if (prevFormArtisan != null) {
                            FxAdminUi.selectComboById(artisanCombo, prevFormArtisan);
                        } else if (!artisanCombo.getItems().isEmpty()) {
                            artisanCombo.getSelectionModel().selectFirst();
                        }
                        populateProductsForFormArtisan();
                    } finally {
                        refreshingUi = false;
                    }
                    loadStoriesForSelectedFilter();
                },
                statusSink,
                onAuthLost);
    }

    private void loadStoriesForSelectedFilter() {
        Long artisanId = FxAdminUi.selectedComboId(filterArtisanCombo);
        if (artisanId == null) {
            this.stories = List.of();
            table.getItems().clear();
            clearForm();
            return;
        }
        FxAsyncRunner.run(this, "Loading artisan stories",
                () -> storyService.findByArtisanId(artisanId),
                rows -> {
                    this.stories = rows == null ? List.of() : List.copyOf(rows);
                    table.getItems().setAll(this.stories);
                    reselect();
                },
                statusSink,
                onAuthLost);
    }

    private void populateProductsForFormArtisan() {
        Long artisanId = FxAdminUi.selectedComboId(artisanCombo);
        Long prevProd = FxAdminUi.selectedComboId(productCombo);
        productCombo.getItems().clear();
        productCombo.getItems().add(new ComboItem<>(null, "(General Artisan Story — All Products)", null));
        if (artisanId != null) {
            for (Product p : products) {
                if (artisanId.equals(p.getArtisanId())) {
                    productCombo.getItems().add(new ComboItem<>(
                            p.getId(), p.getName() + " (" + p.getProductSku() + ")", p));
                }
            }
        }
        if (prevProd != null) {
            FxAdminUi.selectComboById(productCombo, prevProd);
        } else {
            productCombo.getSelectionModel().selectFirst();
        }
    }

    private void onRowSelected(ArtisanStory st) {
        if (st == null) {
            selectedStory = null;
            updateButtons();
            return;
        }
        selectedStory = st;
        refreshingUi = true;
        try {
            FxAdminUi.selectComboById(artisanCombo, st.getArtisanId());
            populateProductsForFormArtisan();
            FxAdminUi.selectComboById(productCombo, st.getProductId());
        } finally {
            refreshingUi = false;
        }
        titleField.setText(st.getTitle());
        storyTypeCombo.setValue(st.getStoryType());
        narrativeArea.setText(st.getNarrative());
        updateButtons();
    }

    private void reselect() {
        if (selectedStory == null || selectedStory.getId() == null) {
            return;
        }
        Long id = selectedStory.getId();
        for (ArtisanStory st : stories) {
            if (id.equals(st.getId())) {
                table.getSelectionModel().select(st);
                return;
            }
        }
        clearForm();
    }

    private void setMutationBusy(boolean busy) {
        this.mutationInFlight = busy;
        updateButtons();
    }

    private void updateButtons() {
        boolean hasSel = !mutationInFlight && selectedStory != null && selectedStory.getId() != null;
        createButton.setDisable(mutationInFlight);
        updateButton.setDisable(!hasSel);
        deleteButton.setDisable(!hasSel);
    }

    public void clearForm() {
        table.getSelectionModel().clearSelection();
        selectedStory = null;
        if (!artisanCombo.getItems().isEmpty()) {
            Long fId = FxAdminUi.selectedComboId(filterArtisanCombo);
            if (fId != null) {
                refreshingUi = true;
                try {
                    FxAdminUi.selectComboById(artisanCombo, fId);
                } finally {
                    refreshingUi = false;
                }
            }
        }
        populateProductsForFormArtisan();
        if (!productCombo.getItems().isEmpty()) {
            productCombo.getSelectionModel().selectFirst();
        }
        titleField.clear();
        storyTypeCombo.setValue(StoryType.HERITAGE);
        narrativeArea.clear();
        updateButtons();
    }

    public void createStory() {
        if (mutationInFlight) {
            return;
        }
        ArtisanStory draft = buildDraft(null);
        setMutationBusy(true);
        FxAsyncRunner.run(this, "Creating story",
                () -> storyService.createStory(draft),
                saved -> {
                    selectedStory = saved;
                    FxAdminUi.selectComboById(filterArtisanCombo, saved.getArtisanId());
                    loadStoriesForSelectedFilter();
                },
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    public void updateStory() {
        if (mutationInFlight || selectedStory == null) {
            return;
        }
        ArtisanStory draft = buildDraft(selectedStory.getId());
        setMutationBusy(true);
        FxAsyncRunner.run(this, "Updating story",
                () -> storyService.updateStory(draft),
                saved -> {
                    selectedStory = saved;
                    FxAdminUi.selectComboById(filterArtisanCombo, saved.getArtisanId());
                    loadStoriesForSelectedFilter();
                },
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    public void deleteStory() {
        deleteStory(true);
    }

    public void deleteStory(boolean askConfirmation) {
        if (mutationInFlight || selectedStory == null) {
            return;
        }
        long id = selectedStory.getId();
        if (askConfirmation) {
            boolean confirmed = FxDialogs.confirmDelete(
                    FxAdminUi.windowOf(this),
                    "Confirm Story Deletion",
                    "Delete story '" + selectedStory.getTitle() + "'?",
                    "Delete Story");
            if (!confirmed || mutationInFlight) {
                return;
            }
        }
        setMutationBusy(true);
        FxAsyncRunner.run(this, "Deleting story",
                () -> {
                    storyService.deleteStory(id);
                    return Boolean.TRUE;
                },
                ok -> {
                    clearForm();
                    loadStoriesForSelectedFilter();
                },
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    private ArtisanStory buildDraft(Long id) {
        return new ArtisanStory(
                id,
                FxAdminUi.selectedComboId(artisanCombo),
                FxAdminUi.selectedComboId(productCombo),
                titleField.getText(),
                storyTypeCombo.getValue(),
                narrativeArea.getText(),
                null,
                null);
    }

    private record Snapshot(List<Artisan> artisans, List<Product> products) {
    }
}
