package com.tibeb.ui.fx;

import com.tibeb.domain.ArchivalStatus;
import com.tibeb.domain.Artisan;
import com.tibeb.service.ArtisanService;
import com.tibeb.service.MediaCatalogService;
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

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Step 5: Functionality #1 Administrator Artisan Registry & Management in JavaFX 24.
 */
public final class ArtisansScreen extends BorderPane implements FxView {

    private final ArtisanService artisanService;
    private final Consumer<String> statusSink;
    private final Runnable onAuthLost;

    final ComboBox<String> statusFilterCombo = new ComboBox<>();
    final TableView<Artisan> table = new TableView<>();

    final TextField codeField = new TextField();
    final Button suggestCodeButton = FxTheme.secondaryButton("Suggest");
    final TextField fullNameField = new TextField();
    final TextField regionField = new TextField();
    final TextField townField = new TextField();
    final TextField specialtyField = new TextField();
    final Spinner<Integer> yearsSpinner = new Spinner<>(0, 100, 0);
    final TextField contactField = new TextField();
    final TextArea bioArea = new TextArea();
    final Label selectionLabel = new Label("Creating New Artisan (blank code auto-generates ART-YYYY-NNNN)");
    final VBox artisanMediaPanel = FxMediaSupport.buildCompactContextMediaPanel("Craft Practice Context (Illustrative)", 96, 62);

    final Button registerButton = FxTheme.primaryButton("Register Artisan");
    final Button updateButton = FxTheme.goldButton("Save Changes");
    final Button archiveButton = FxTheme.secondaryButton("Archive");
    final Button reactivateButton = FxTheme.secondaryButton("Reactivate");
    final Button deleteButton = FxTheme.dangerLinkButton("Delete");
    final Button clearButton = FxTheme.secondaryButton("Clear");

    private List<Artisan> currentRows = List.of();
    private Artisan selectedArtisan;
    private boolean mutationInFlight;

    public ArtisansScreen(ArtisanService artisanService,
                          Consumer<String> statusSink,
                          Runnable onAuthLost) {
        this.artisanService = Objects.requireNonNull(artisanService, "artisanService");
        this.statusSink = statusSink;
        this.onAuthLost = onAuthLost;

        getStyleClass().add("tibeb-page");
        setMinSize(0, 0);

        statusFilterCombo.getItems().addAll("ALL", "ACTIVE", "ARCHIVED");
        statusFilterCombo.setValue("ALL");
        Label filterLbl = new Label("Filter Status:");
        filterLbl.setStyle("-fx-font-weight: 600;");
        filterLbl.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        HBox filterBar = new HBox(8, filterLbl, statusFilterCombo);
        filterBar.setAlignment(Pos.CENTER_RIGHT);

        HBox top = FxTheme.screenHeader(
                "የእጅ ጥበብ ባለሙያዎች",
                "Artisan Registry",
                "Functionality #1 — Register, update, archive, reactivate, and check duplicate artisan profiles",
                filterBar);
        BorderPane.setMargin(top, new Insets(0, 0, 12, 0));
        setTop(top);

        // Center Table
        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        FxAdminUi.installEmptyPlaceholder(table, "No artisans yet",
                "Register an artisan using the form on the right.", "basket");

        TableColumn<Artisan, Number> idCol = FxAdminUi.narrowColumn("ID", 54);
        idCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().getId()));
        TableColumn<Artisan, String> codeCol = FxAdminUi.sizedColumn(new TableColumn<>("Code"), 115, 130);
        codeCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getArtisanCode()));
        TableColumn<Artisan, String> nameCol = FxAdminUi.sizedColumn(new TableColumn<>("Full Name"), 170, 200);
        nameCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getFullName()));
        FxTheme.installEthiopicTextColumn(nameCol);
        TableColumn<Artisan, String> regionCol = FxAdminUi.sizedColumn(new TableColumn<>("Region"), 105, 120);
        regionCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getRegion()));
        FxTheme.installEthiopicTextColumn(regionCol);
        TableColumn<Artisan, String> townCol = FxAdminUi.sizedColumn(new TableColumn<>("Town/Community"), 125, 145);
        townCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getTownOrCommunity()));
        FxTheme.installEthiopicTextColumn(townCol);
        TableColumn<Artisan, String> specCol = FxAdminUi.sizedColumn(new TableColumn<>("Specialty"), 155, 185);
        specCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getCraftSpecialty()));
        FxTheme.installEthiopicTextColumn(specCol);
        TableColumn<Artisan, Number> expCol = FxAdminUi.narrowColumn("Exp (yrs)", 74);
        expCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().getYearsExperience()));
        TableColumn<Artisan, String> stCol = FxAdminUi.sizedColumn(new TableColumn<>("Status"), 96, 108);
        stCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getStatus().name()));
        FxTheme.installStatusBadgeColumn(stCol);
        table.getColumns().addAll(List.of(idCol, codeCol, nameCol, regionCol, townCol, specCol, expCol, stCol));

        VBox listCard = FxTheme.card("Registered Artisans", table);

        // Right Edit/Create Card
        selectionLabel.getStyleClass().add("tibeb-subtitle");
        selectionLabel.setWrapText(true);

        codeField.setPrefColumnCount(8);
        codeField.setMinWidth(75);
        suggestCodeButton.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        HBox codeRow = new HBox(6, codeField, suggestCodeButton);
        HBox.setHgrow(codeField, Priority.ALWAYS);
        FxFonts.installEthiopicInputSupport(codeField);
        yearsSpinner.setEditable(true);
        bioArea.setPrefRowCount(4);
        bioArea.setWrapText(true);

        GridPane formGrid = FxAdminUi.createFormGrid();
        int row = 0;
        FxAdminUi.addFormRow(formGrid, row++, "Artisan Code:", codeRow);
        FxAdminUi.addFormRow(formGrid, row++, "Full Name *:", fullNameField);
        FxAdminUi.addFormRow(formGrid, row++, "Region *:", regionField);
        FxAdminUi.addFormRow(formGrid, row++, "Town / Community:", townField);
        FxAdminUi.addFormRow(formGrid, row++, "Craft Specialty *:", specialtyField);
        FxAdminUi.addFormRow(formGrid, row++, "Years Experience:", yearsSpinner);
        FxAdminUi.addFormRow(formGrid, row++, "Contact Info:", contactField);
        FxAdminUi.addFormRow(formGrid, row, "Background Bio:", bioArea);

        FlowPane actionButtons = FxTheme.buttonRow(
                registerButton, updateButton, archiveButton, reactivateButton, clearButton, deleteButton);

        VBox formBody = new VBox(8, selectionLabel, artisanMediaPanel, FxAdminUi.wrapFormScroll(formGrid), actionButtons);
        VBox.setVgrow(formBody.getChildren().get(2), Priority.ALWAYS);
        VBox formCard = FxTheme.card("Artisan Profile Form", formBody);
        formCard.setMinWidth(350);
        formCard.setPrefWidth(400);

        setCenter(FxAdminUi.splitWorkspace(listCard, formCard, 0.58));

        wireEvents();
        updateButtonStates();
        updateArtisanMediaPreview();
    }

    private void wireEvents() {
        statusFilterCombo.setOnAction(e -> refreshData());
        table.getSelectionModel().selectedItemProperty().addListener((obs, oldV, newV) -> populateSelected(newV));
        specialtyField.textProperty().addListener((obs, o, n) -> updateArtisanMediaPreview());
        regionField.textProperty().addListener((obs, o, n) -> updateArtisanMediaPreview());
        suggestCodeButton.setOnAction(e -> suggestCode());
        clearButton.setOnAction(e -> clearForm());
        registerButton.setOnAction(e -> registerArtisan());
        updateButton.setOnAction(e -> updateArtisan());
        archiveButton.setOnAction(e -> changeStatus(true));
        reactivateButton.setOnAction(e -> changeStatus(false));
        deleteButton.setOnAction(e -> deleteArtisan());
    }

    @Override
    public void refreshData() {
        String filter = statusFilterCombo.getValue();
        FxAsyncRunner.run(this, "Loading artisans",
                () -> {
                    if ("ACTIVE".equals(filter)) {
                        return artisanService.findByStatus(ArchivalStatus.ACTIVE);
                    }
                    if ("ARCHIVED".equals(filter)) {
                        return artisanService.findByStatus(ArchivalStatus.ARCHIVED);
                    }
                    return artisanService.findAll();
                },
                rows -> {
                    this.currentRows = rows == null ? List.of() : List.copyOf(rows);
                    table.getItems().setAll(this.currentRows);
                    reselectIfPresent();
                },
                statusSink,
                onAuthLost);
    }

    private void reselectIfPresent() {
        if (selectedArtisan == null || selectedArtisan.getId() == null) {
            return;
        }
        Long targetId = selectedArtisan.getId();
        for (Artisan a : currentRows) {
            if (targetId.equals(a.getId())) {
                table.getSelectionModel().select(a);
                return;
            }
        }
        clearForm();
    }

    private void populateSelected(Artisan a) {
        if (a == null) {
            selectedArtisan = null;
            updateButtonStates();
            return;
        }
        selectedArtisan = a;
        codeField.setText(a.getArtisanCode());
        fullNameField.setText(a.getFullName());
        regionField.setText(a.getRegion());
        townField.setText(a.getTownOrCommunity());
        specialtyField.setText(a.getCraftSpecialty());
        yearsSpinner.getValueFactory().setValue(a.getYearsExperience());
        contactField.setText(a.getContactInfo());
        bioArea.setText(a.getBackgroundBio());
        selectionLabel.setText("Editing ID #" + a.getId() + " (" + a.getArtisanCode() + " — " + a.getStatus() + ")");
        updateButtonStates();
    }

    private void setMutationBusy(boolean busy) {
        this.mutationInFlight = busy;
        updateButtonStates();
    }

    private void updateButtonStates() {
        boolean hasSel = !mutationInFlight && selectedArtisan != null && selectedArtisan.getId() != null;
        registerButton.setDisable(mutationInFlight);
        updateButton.setDisable(!hasSel);
        deleteButton.setDisable(!hasSel);
        archiveButton.setDisable(!hasSel || selectedArtisan.getStatus() != ArchivalStatus.ACTIVE);
        reactivateButton.setDisable(!hasSel || selectedArtisan.getStatus() != ArchivalStatus.ARCHIVED);
    }

    public void clearForm() {
        table.getSelectionModel().clearSelection();
        selectedArtisan = null;
        codeField.clear();
        fullNameField.clear();
        regionField.clear();
        townField.clear();
        specialtyField.clear();
        yearsSpinner.getValueFactory().setValue(0);
        contactField.clear();
        bioArea.clear();
        selectionLabel.setText("Creating New Artisan (blank code auto-generates ART-YYYY-NNNN)");
        updateButtonStates();
        updateArtisanMediaPreview();
    }

    private void updateArtisanMediaPreview() {
        String spec = specialtyField.getText();
        String reg = regionField.getText();
        String seed = selectedArtisan != null && selectedArtisan.getArtisanCode() != null
                ? "art:" + selectedArtisan.getArtisanCode()
                : "art:" + spec;
        FxMediaSupport.updateContextMediaPanel(
                artisanMediaPanel,
                MediaCatalogService.bundled().selectArtisanMedia(spec, reg, seed, FxMediaSupport.currentRotationEpoch()),
                spec,
                "Practice Ref.",
                "Vector craft emblem (illustrative artisan photo appears for Weaving / Basketry / Coffee)");
    }

    private void suggestCode() {
        FxAsyncRunner.run(this, "Suggesting artisan code",
                artisanService::suggestNextArtisanCode,
                codeField::setText,
                statusSink,
                onAuthLost);
    }

    public void registerArtisan() {
        if (mutationInFlight) {
            return;
        }
        String name = fullNameField.getText();
        String region = regionField.getText();
        setMutationBusy(true);
        FxAsyncRunner.run(this, "Checking potential duplicate artisans",
                () -> artisanService.findPotentialDuplicates(name, region),
                dups -> {
                    if (!dups.isEmpty()) {
                        String names = dups.stream()
                                .map(a -> a.getFullName() + " (" + a.getArtisanCode() + ")")
                                .reduce((a, b) -> a + ", " + b)
                                .orElse("");
                        boolean ok = FxDialogs.confirmWarning(
                                FxAdminUi.windowOf(this),
                                "Potential Duplicate Artisan Warning",
                                "Similar artisan profile(s) already exist in " + region.trim() + ":\n" + names
                                        + "\n\nRegister as a distinct artisan record anyway?",
                                "Register Anyway");
                        if (!ok) {
                            setMutationBusy(false);
                            return;
                        }
                    }
                    Artisan draft = buildDraft(null, ArchivalStatus.ACTIVE);
                    FxAsyncRunner.run(this, "Registering artisan",
                            () -> artisanService.registerArtisan(draft),
                            saved -> {
                                selectedArtisan = saved;
                                refreshData();
                            },
                            statusSink,
                            onAuthLost,
                            () -> setMutationBusy(false));
                },
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    public void updateArtisan() {
        if (mutationInFlight || selectedArtisan == null) {
            return;
        }
        Artisan draft = buildDraft(selectedArtisan.getId(), selectedArtisan.getStatus());
        setMutationBusy(true);
        FxAsyncRunner.run(this, "Updating artisan",
                () -> artisanService.updateArtisan(draft),
                saved -> {
                    selectedArtisan = saved;
                    refreshData();
                },
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    public void changeStatus(boolean archive) {
        if (mutationInFlight || selectedArtisan == null) {
            return;
        }
        long id = selectedArtisan.getId();
        setMutationBusy(true);
        FxAsyncRunner.run(this, archive ? "Archiving artisan" : "Reactivating artisan",
                () -> archive ? artisanService.archiveArtisan(id) : artisanService.reactivateArtisan(id),
                saved -> {
                    selectedArtisan = saved;
                    refreshData();
                },
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    public void deleteArtisan() {
        deleteArtisan(true);
    }

    public void deleteArtisan(boolean askConfirmation) {
        if (mutationInFlight || selectedArtisan == null) {
            return;
        }
        long id = selectedArtisan.getId();
        if (askConfirmation) {
            boolean confirmed = FxDialogs.confirmDelete(
                    FxAdminUi.windowOf(this),
                    "Confirm Artisan Deletion",
                    "Delete artisan '" + selectedArtisan.getFullName() + "'?\n"
                            + "(Blocked automatically if products or stories still reference this artisan.)",
                    "Delete Artisan");
            if (!confirmed || mutationInFlight) {
                return;
            }
        }
        setMutationBusy(true);
        FxAsyncRunner.run(this, "Deleting artisan",
                () -> {
                    artisanService.deleteArtisan(id);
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

    private Artisan buildDraft(Long id, ArchivalStatus status) {
        yearsSpinner.commitValue();
        return new Artisan(
                id,
                codeField.getText(),
                fullNameField.getText(),
                regionField.getText(),
                townField.getText(),
                specialtyField.getText(),
                yearsSpinner.getValue() == null ? 0 : yearsSpinner.getValue(),
                bioArea.getText(),
                contactField.getText(),
                status,
                null,
                null);
    }
}
