package com.tibeb.ui.fx;

import com.tibeb.domain.SaleRecordStatus;
import com.tibeb.domain.ValidationException;
import com.tibeb.service.AdminSummary;
import com.tibeb.service.AuthService;
import com.tibeb.service.BackupService;
import com.tibeb.service.MediaAssetRecord;
import com.tibeb.service.MediaCatalogService;
import com.tibeb.service.ReportFilter;
import com.tibeb.service.ReportGenerator;
import com.tibeb.service.ReportService;
import com.tibeb.service.ReportTableData;
import com.tibeb.service.UserSummary;
import com.tibeb.ui.ComboItem;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.SplitPane;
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
import javafx.scene.paint.Color;
import javafx.stage.FileChooser;

import java.io.File;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Step 5: Functionality #10 Administrator Reports, CSV Export, Administrator Accounts,
 * and WAL-Safe Backup & Restore in JavaFX 24.
 */
public final class AdminScreen extends BorderPane implements FxView {

    private final ReportService reportService;
    private final AuthService authService;
    private final BackupService backupService;
    private final Path databasePath;
    private final Path backupsDirectory;
    private final Consumer<String> statusSink;
    private final Runnable onSessionChanged;
    private final Runnable onChangePasswordRequested;

    final TabPane tabs = new TabPane();

    // Tab 1: Reports & CSV Export
    final ComboBox<ComboItem<ReportGenerator<?>>> generatorCombo = new ComboBox<>();
    final TextField fromDateField = new TextField();
    final TextField toDateField = new TextField();
    final ComboBox<String> saleStatusCombo = new ComboBox<>();
    final Button generateReportButton = FxTheme.primaryButton("Generate Report");
    final Button exportCsvButton = FxTheme.goldButton("Export CSV...");
    final TableView<List<String>> reportTable = new TableView<>();
    final TextArea summaryArea = new TextArea();
    final Canvas chartCanvas = new Canvas(340, 175);
    private List<BarMetric> currentMetrics = List.of();
    private long reportGeneration;
    private boolean hasReportData;
    private boolean csvExportInFlight;

    // Tab 2: Administrator Accounts
    final TableView<AdminSummary> adminTable = new TableView<>();
    final TextField newEmailField = new TextField();
    final TextField newFullNameField = new TextField();
    final PasswordField newPasswordField = new PasswordField();
    final PasswordField confirmPasswordField = new PasswordField();
    final TextField editFullNameField = new TextField();
    final TextField editEmailField = new TextField();
    final Button createAdminButton = FxTheme.primaryButton("Create Administrator");
    final Button updateProfileButton = FxTheme.goldButton("Save Admin Profile");
    final Button toggleActiveButton = FxTheme.secondaryButton("Activate / Deactivate");
    final Button changeMyPasswordButton = FxTheme.secondaryButton("Change My Password...");
    private List<AdminSummary> admins = List.of();
    private AdminSummary selectedAdmin;

    // Tab 3: Registered Users (Read/Status Governance Only — zero role promotion)
    final TableView<UserSummary> userTable = new TableView<>();
    final Button refreshUsersButton = FxTheme.secondaryButton("Refresh Users");
    final Button toggleUserActiveButton = FxTheme.secondaryButton("Activate / Deactivate User");
    private List<UserSummary> users = List.of();
    private UserSummary selectedUser;

    // Tab 4: Backup & Restore
    final Label dbPathLabel = new Label();
    final Button createBackupButton = FxTheme.primaryButton("Create Database Backup...");
    final Button restoreBackupButton = FxTheme.goldButton("Restore Database Backup...");
    final TextArea backupInfoArea = new TextArea();
    private boolean backupOrRestoreInFlight;

    public AdminScreen(ReportService reportService,
                       AuthService authService,
                       BackupService backupService,
                       Path databasePath,
                       Path backupsDirectory,
                       Consumer<String> statusSink,
                       Runnable onSessionChanged,
                       Runnable onChangePasswordRequested) {
        this.reportService = Objects.requireNonNull(reportService, "reportService");
        this.authService = Objects.requireNonNull(authService, "authService");
        this.backupService = Objects.requireNonNull(backupService, "backupService");
        this.databasePath = Objects.requireNonNull(databasePath, "databasePath");
        this.backupsDirectory = Objects.requireNonNull(backupsDirectory, "backupsDirectory");
        this.statusSink = statusSink;
        this.onSessionChanged = onSessionChanged;
        this.onChangePasswordRequested = onChangePasswordRequested != null ? onChangePasswordRequested : () -> {};

        getStyleClass().add("tibeb-page");
        setMinSize(0, 0);
        tabs.setMinSize(0, 0);
        FxFonts.installEthiopicInputSupport(summaryArea);
        FxFonts.installEthiopicInputSupport(fromDateField);
        FxFonts.installEthiopicInputSupport(toDateField);

        HBox top = FxTheme.screenHeader(
                "አስተዳደር እና ሪፖርቶች",
                "Administration, Reports & Backups",
                "Functionality #10 — Polymorphic reports, formula-safe CSV export, account management, and WAL-safe backup/restore",
                null);
        BorderPane.setMargin(top, new Insets(0, 0, 12, 0));
        setTop(top);

        Tab reportsTab = new Tab("Reports and CSV Export", buildReportsTab());
        reportsTab.setClosable(false);
        Tab adminsTab = new Tab("Administrator Accounts", buildAdminsTab());
        adminsTab.setClosable(false);
        Tab usersTab = new Tab("Registered Users", buildUsersTab());
        usersTab.setClosable(false);
        Tab backupTab = new Tab("Backup and Restore", buildBackupTab());
        backupTab.setClosable(false);
        tabs.getTabs().addAll(reportsTab, adminsTab, usersTab, backupTab);
        setCenter(tabs);
    }

    private javafx.scene.Node buildReportsTab() {
        saleStatusCombo.getItems().addAll("ALL", "RECORDED", "VOIDED");
        saleStatusCombo.setValue("ALL");
        fromDateField.setPromptText("YYYY-MM-DD");
        fromDateField.setPrefWidth(115);
        toDateField.setPromptText("YYYY-MM-DD");
        toDateField.setPrefWidth(115);

        FlowPane bar = FxTheme.buttonRow(
                boldLabel("Report:"), generatorCombo,
                boldLabel("From:"), fromDateField,
                boldLabel("To:"), toDateField,
                boldLabel("Sale Status:"), saleStatusCombo,
                generateReportButton, exportCsvButton);
        Label scopeNote = new Label(
                "Note: Date & Sale Status filters apply to Sales & Earnings Report; Registry/Product/Category reports return all-time cumulative snapshots.");
        scopeNote.getStyleClass().add("tibeb-subtitle");
        scopeNote.setWrapText(true);
        VBox filterBody = new VBox(8, bar, scopeNote);
        VBox filterCard = FxTheme.card("Report Selection & Date/Status Filter", filterBody);

        reportTable.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        FxAdminUi.installEmptyPlaceholder(reportTable, "No report rows",
                "Select a report and click Generate Report.", "weaving");
        VBox tableCard = FxTheme.card("Report Data", reportTable);
        tableCard.setMinHeight(190);
        tableCard.setPrefHeight(250);

        summaryArea.setEditable(false);
        summaryArea.setWrapText(true);
        summaryArea.getStyleClass().addAll("tibeb-mono", "tibeb-ethiopic-input");
        FxFonts.installEthiopicInputSupport(summaryArea);
        summaryArea.setPrefRowCount(6);
        summaryArea.setMinHeight(140);

        chartCanvas.setWidth(390);
        chartCanvas.setHeight(156);
        VBox chartBox = new VBox(chartCanvas);
        chartBox.setAlignment(Pos.CENTER);
        chartBox.setMinWidth(396);
        chartBox.setMinHeight(160);
        chartBox.getStyleClass().add("tibeb-card-cream");
        paintChart();

        HBox summaryBody = new HBox(14, summaryArea, chartBox);
        HBox.setHgrow(summaryArea, Priority.ALWAYS);
        VBox summaryCard = FxTheme.card("Report Summary & Live Metric Chart", summaryBody);
        summaryCard.setMinHeight(210);
        summaryCard.setPrefHeight(230);

        SplitPane split = new SplitPane(tableCard, summaryCard);
        split.setMinSize(0, 420);
        split.setPrefHeight(480);
        split.setOrientation(Orientation.VERTICAL);
        split.setDividerPositions(0.52);

        exportCsvButton.setDisable(true);
        generateReportButton.setOnAction(e -> runSelectedReport());
        exportCsvButton.setOnAction(e -> chooseAndExportCsv());

        VBox spotlightCard = buildDashboardMediaSpotlightCard();

        VBox content = new VBox(10, filterCard, split, spotlightCard);
        content.setPadding(new Insets(8, 0, 8, 0));
        javafx.scene.control.ScrollPane scroll = FxAdminUi.wrapFormScroll(content);
        scroll.setPadding(Insets.EMPTY);
        return scroll;
    }

    private VBox buildDashboardMediaSpotlightCard() {
        javafx.scene.layout.StackPane thumb = new javafx.scene.layout.StackPane();
        thumb.getStyleClass().add("tibeb-media-viewport");
        thumb.setMinSize(148, 86);
        thumb.setPrefSize(148, 86);
        thumb.setMaxSize(148, 86);

        Label titleLbl = new Label("Curated Craft Archive Spotlight");
        titleLbl.getStyleClass().add("tibeb-media-context-title");
        Label descLbl = new Label("Loading curated Ethiopian craft imagery...");
        descLbl.setWrapText(true);
        Label creditLbl = new Label();
        creditLbl.getStyleClass().add("tibeb-media-attribution");
        creditLbl.setWrapText(true);

        Button nextBtn = FxTheme.secondaryButton("Next Visual");
        Runnable reload = () -> {
            Optional<MediaAssetRecord> spotlight = MediaCatalogService.bundled()
                    .selectSpotlight("admin-dashboard", FxMediaSupport.currentRotationEpoch());
            FxMediaSupport.loadCraftMedia(thumb, spotlight, "Traditional Weaving", 148, 86, false,
                    spotlight.isPresent() ? "Archive Ref." : null,
                    applied -> {
                        if (applied != null) {
                            titleLbl.setText(applied.craftCategory() + " — " + applied.fileName());
                            descLbl.setText(applied.description());
                            creditLbl.setText(applied.attribution() + " · " + applied.license());
                        } else {
                            titleLbl.setText("Vector Craft Fallback Active");
                            descLbl.setText("Offline heritage vector placeholder.");
                            creditLbl.setText("");
                        }
                    });
        };
        nextBtn.setOnAction(e -> {
            FxMediaSupport.advanceRotationEpoch();
            reload.run();
        });
        reload.run();

        VBox textCol = new VBox(4, titleLbl, descLbl, creditLbl);
        HBox.setHgrow(textCol, Priority.ALWAYS);
        HBox row = new HBox(12, thumb, textCol, nextBtn);
        row.setAlignment(Pos.CENTER_LEFT);
        return FxTheme.card("Heritage Cultural Archive Spotlight (Illustrative Offline Media)", row);
    }

    private javafx.scene.Node buildAdminsTab() {
        adminTable.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        FxAdminUi.installEmptyPlaceholder(adminTable, "No administrator accounts loaded",
                "Refresh or create an administrator account.", "woodwork");

        TableColumn<AdminSummary, Number> idCol = FxAdminUi.narrowColumn("ID", 48);
        idCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().id()));
        TableColumn<AdminSummary, String> userCol = FxAdminUi.sizedColumn(new TableColumn<>("Username"), 105, 130);
        userCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().username()));
        TableColumn<AdminSummary, String> emailCol = FxAdminUi.sizedColumn(new TableColumn<>("Email"), 155, 185);
        emailCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(
                c.getValue().email().isBlank() ? "—" : c.getValue().email()));
        TableColumn<AdminSummary, String> nameCol = FxAdminUi.sizedColumn(new TableColumn<>("Full Name"), 145, 175);
        nameCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().fullName()));
        FxTheme.installEthiopicTextColumn(nameCol);
        TableColumn<AdminSummary, String> googleCol = FxAdminUi.sizedColumn(new TableColumn<>("Google"), 76, 86);
        googleCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().googleLinked() ? "Linked" : "—"));
        TableColumn<AdminSummary, String> stCol = FxAdminUi.sizedColumn(new TableColumn<>("Status"), 86, 98);
        stCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().active() ? "ACTIVE" : "INACTIVE"));
        FxTheme.installStatusBadgeColumn(stCol);
        TableColumn<AdminSummary, Number> failCol = FxAdminUi.narrowColumn("Failed Logins", 92);
        failCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().failedLoginAttempts()));
        TableColumn<AdminSummary, String> lockCol = FxAdminUi.sizedColumn(new TableColumn<>("Locked Until"), 135, 160);
        lockCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(
                c.getValue().lockedUntil() == null ? "" : c.getValue().lockedUntil().toString()));
        adminTable.getColumns().addAll(List.of(idCol, userCol, emailCol, nameCol, googleCol, stCol, failCol, lockCol));

        VBox listCard = FxTheme.card("Administrator Accounts", adminTable);
        listCard.setMinWidth(0);

        newEmailField.setPromptText("admin@example.com");
        editEmailField.setPromptText("admin@example.com");
        for (TextField tf : List.of(editFullNameField, editEmailField, newFullNameField, newEmailField, newPasswordField, confirmPasswordField)) {
            tf.setPrefColumnCount(14);
            tf.setMinWidth(90);
        }

        GridPane forms = FxAdminUi.createFormGrid();
        int r = 0;
        FxAdminUi.addFormRow(forms, r++, "Selected Full Name:", editFullNameField);
        FxAdminUi.addFormRow(forms, r++, "Selected Email:", editEmailField);
        FxAdminUi.addFormRow(forms, r++, "New Full Name *:", newFullNameField);
        FxAdminUi.addFormRow(forms, r++, "New Email *:", newEmailField);
        FxAdminUi.addFormRow(forms, r++, "New Password (" + com.tibeb.service.PasswordPolicy.MIN_LENGTH + "+) *:",
                FxTheme.passwordToggleRow(newPasswordField));
        FxAdminUi.addFormRow(forms, r, "Confirm Password *:", FxTheme.passwordToggleRow(confirmPasswordField));

        FlowPane btns = FxTheme.buttonRow(
                changeMyPasswordButton, updateProfileButton, toggleActiveButton, createAdminButton);
        btns.setPrefWrapLength(340);

        VBox rightBody = new VBox(10, FxAdminUi.wrapFormScroll(forms), btns);
        VBox.setVgrow(rightBody.getChildren().getFirst(), Priority.ALWAYS);
        VBox rightCard = FxTheme.card("Administrator Account Actions", rightBody);
        rightCard.setMinWidth(290);
        rightCard.setPrefWidth(390);

        adminTable.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> onAdminSelected(n));
        createAdminButton.setOnAction(e -> createAdmin());
        updateProfileButton.setOnAction(e -> updateSelectedProfile());
        toggleActiveButton.setOnAction(e -> toggleSelectedActive());
        changeMyPasswordButton.setOnAction(e -> onChangePasswordRequested.run());
        updateProfileButton.setDisable(true);
        toggleActiveButton.setDisable(true);

        SplitPane split = FxAdminUi.splitWorkspace(listCard, rightCard, 0.56);
        split.setPadding(new Insets(8, 0, 0, 0));
        return split;
    }

    private javafx.scene.Node buildUsersTab() {
        userTable.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        FxAdminUi.installEmptyPlaceholder(userTable, "No ordinary users registered yet",
                "Users who register with email/password or Google appear here (USER role only).", "basket");

        TableColumn<UserSummary, Number> idCol = FxAdminUi.narrowColumn("ID", 52);
        idCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().id()));
        TableColumn<UserSummary, String> emailCol = FxAdminUi.sizedColumn(new TableColumn<>("Email"), 185, 220);
        emailCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().email()));
        TableColumn<UserSummary, String> nameCol = FxAdminUi.sizedColumn(new TableColumn<>("Full Name"), 155, 190);
        nameCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().fullName()));
        FxTheme.installEthiopicTextColumn(nameCol);
        TableColumn<UserSummary, String> authCol = FxAdminUi.sizedColumn(new TableColumn<>("Auth Method"), 130, 155);
        authCol.setCellValueFactory(c -> {
            UserSummary u = c.getValue();
            String label = u.hasLocalPassword() && u.googleLinked()
                    ? "Password + Google"
                    : (u.googleLinked() ? "Google OAuth" : "Email & Password");
            return new ReadOnlyStringWrapper(label);
        });
        TableColumn<UserSummary, String> stCol = FxAdminUi.sizedColumn(new TableColumn<>("Status"), 92, 105);
        stCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().active() ? "ACTIVE" : "INACTIVE"));
        FxTheme.installStatusBadgeColumn(stCol);
        TableColumn<UserSummary, Number> failCol = FxAdminUi.narrowColumn("Failed Logins", 92);
        failCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().failedLoginAttempts()));
        TableColumn<UserSummary, String> lockCol = FxAdminUi.sizedColumn(new TableColumn<>("Locked Until"), 135, 160);
        lockCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(
                c.getValue().lockedUntil() == null ? "" : c.getValue().lockedUntil().toString()));
        userTable.getColumns().addAll(List.of(idCol, emailCol, nameCol, authCol, stCol, failCol, lockCol));

        Label roleNote = new Label(
                "Registered ordinary users hold strictly the USER role (Home, Catalogue, Story Access, and personal Account Info) and cannot be promoted here.");
        roleNote.getStyleClass().add("tibeb-subtitle");
        roleNote.setWrapText(true);

        toggleUserActiveButton.setDisable(true);
        userTable.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> onUserSelected(n));
        refreshUsersButton.setOnAction(e -> loadUsers());
        toggleUserActiveButton.setOnAction(e -> toggleSelectedUserActive());

        FlowPane actions = FxTheme.buttonRow(refreshUsersButton, toggleUserActiveButton);
        actions.setAlignment(Pos.CENTER_RIGHT);

        VBox body = new VBox(10, roleNote, userTable, actions);
        VBox.setVgrow(userTable, Priority.ALWAYS);
        VBox card = FxTheme.card("Registered Normal Users (USER Role)", body);
        VBox wrapper = new VBox(card);
        wrapper.setPadding(new Insets(8, 0, 0, 0));
        VBox.setVgrow(card, Priority.ALWAYS);
        return wrapper;
    }

    private javafx.scene.Node buildBackupTab() {
        dbPathLabel.setStyle("-fx-font-weight: bold; -fx-text-fill: #3F6A3A;");
        dbPathLabel.setWrapText(true);
        dbPathLabel.setText("Active Database: " + databasePath + "   |   Default Backups Folder: " + backupsDirectory);

        backupInfoArea.setEditable(false);
        backupInfoArea.setWrapText(true);
        backupInfoArea.setPrefRowCount(8);
        backupInfoArea.setText(
                "Backup Policy:\n"
                        + "- Checkpoints SQLite WAL strictly before copying via VACUUM INTO.\n"
                        + "- Validates PRAGMA integrity_check == ok, matching user_version, and all 8 core tables.\n\n"
                        + "Restore Policy:\n"
                        + "- Validates candidate backup file read-only before touching the live database.\n"
                        + "- Creates an automatic pre-restore safety snapshot inside the backups folder.\n"
                        + "- Automatically revalidates your active administrator session against the restored database; "
                        + "if your account is absent or inactive in the restored database, TIBEB returns safely to Visitor Mode.");

        FlowPane btns = FxTheme.buttonRow(createBackupButton, restoreBackupButton);
        VBox cardBody = new VBox(12, dbPathLabel, backupInfoArea, btns);
        VBox.setVgrow(backupInfoArea, Priority.ALWAYS);
        VBox card = FxTheme.card("Offline SQLite WAL-Safe Backup & Verified Restore", cardBody);

        createBackupButton.setOnAction(e -> chooseAndCreateBackup());
        restoreBackupButton.setOnAction(e -> chooseAndRestoreBackup());

        VBox wrapper = new VBox(card);
        wrapper.setPadding(new Insets(8, 0, 0, 0));
        VBox.setVgrow(card, Priority.ALWAYS);
        return wrapper;
    }

    @Override
    public void refreshData() {
        ReportGenerator<?> prev = selectedGenerator();
        String prevTitle = prev != null ? prev.getReportTitle() : null;
        FxAsyncRunner.run(this, "Loading report generators",
                reportService::getGenerators,
                gens -> {
                    generatorCombo.getItems().clear();
                    for (ReportGenerator<?> gen : gens) {
                        generatorCombo.getItems().add(new ComboItem<>(null, gen.getReportTitle(), gen));
                    }
                    boolean restored = false;
                    if (prevTitle != null) {
                        for (ComboItem<ReportGenerator<?>> item : generatorCombo.getItems()) {
                            if (prevTitle.equals(item.label())) {
                                generatorCombo.setValue(item);
                                restored = true;
                                break;
                            }
                        }
                    }
                    if (!restored && !generatorCombo.getItems().isEmpty()) {
                        generatorCombo.getSelectionModel().selectFirst();
                    }
                    runSelectedReport();
                    loadAdmins();
                },
                statusSink,
                onSessionChanged);
    }

    public void runSelectedReport() {
        ReportGenerator<?> gen = selectedGenerator();
        if (gen == null) {
            return;
        }
        String actionLabel = "Generating " + gen.getReportTitle();
        ReportFilter filter = captureFilterOnFx(actionLabel);
        if (filter == null) {
            return;
        }
        long reqGen = ++reportGeneration;
        FxAsyncRunner.run(this, actionLabel,
                () -> reportService.generateReport(gen, filter),
                data -> {
                    if (reqGen == reportGeneration) {
                        applyReportData(data);
                    }
                },
                statusSink,
                onSessionChanged);
    }

    private void applyReportData(ReportTableData data) {
        reportTable.getColumns().clear();
        List<String> headers = data.headers();
        for (int i = 0; i < headers.size(); i++) {
            final int colIdx = i;
            String hdr = headers.get(i);
            TableColumn<List<String>, String> col = new TableColumn<>(hdr);
            col.setCellValueFactory(cell -> {
                List<String> row = cell.getValue();
                return new ReadOnlyStringWrapper(row != null && colIdx < row.size() ? row.get(colIdx) : "");
            });
            configureReportColumnWidth(col, hdr);
            FxTheme.installEthiopicTextColumn(col);
            reportTable.getColumns().add(col);
        }
        reportTable.getItems().setAll(data.rows());

        summaryArea.setText(String.join(System.lineSeparator(), data.summaryLines()));
        hasReportData = true;
        exportCsvButton.setDisable(csvExportInFlight);
        this.currentMetrics = buildChartMetrics(data);
        paintChart();
    }

    private static void configureReportColumnWidth(TableColumn<List<String>, String> col, String header) {
        String h = header == null ? "" : header.toLowerCase();
        if (h.equals("id") || h.equals("qty")) {
            FxAdminUi.sizedColumn(col, 56, 66);
        } else if (h.contains("status") || h.contains("count") || h.contains("date")) {
            FxAdminUi.sizedColumn(col, 108, 125);
        } else if (h.contains("amount") || h.contains("earning") || h.contains("price") || h.contains("total") || h.contains("revenue")) {
            FxAdminUi.sizedColumn(col, 118, 138);
        } else if (h.contains("name") || h.contains("title") || h.contains("specialty") || h.contains("reason") || h.contains("destination") || h.contains("notes")) {
            FxAdminUi.sizedColumn(col, 165, 200);
        } else {
            FxAdminUi.sizedColumn(col, 125, 150);
        }
    }

    List<BarMetric> buildChartMetrics(ReportTableData data) {
        String title = data.title();
        List<BarMetric> bars = new ArrayList<>();
        if ("Sales & Earnings Report".equals(title)) {
            int colStatus = data.headers().indexOf("Record Status");
            long recorded = 0;
            long voided = 0;
            for (List<String> r : data.rows()) {
                String st = colStatus >= 0 && colStatus < r.size() ? r.get(colStatus) : "";
                if (st.contains("VOIDED")) {
                    voided++;
                } else {
                    recorded++;
                }
            }
            bars.add(new BarMetric("Recorded Sales", recorded, recorded + " row(s)", Color.web(FxTheme.GREEN)));
            bars.add(new BarMetric("Voided Sales", voided, voided + " row(s)", Color.web(FxTheme.RED)));
            bars.add(new BarMetric("Total Ledger Rows", data.rows().size(), data.rows().size() + " row(s)", Color.web(FxTheme.GOLD)));
            return bars;
        }
        int colStatus = "Registered Products Report".equals(title)
                ? data.headers().indexOf("Product Status")
                : data.headers().indexOf("Status");
        if (colStatus < 0) {
            colStatus = data.headers().indexOf("Product Status");
        }
        long active = 0;
        long other = 0;
        for (List<String> r : data.rows()) {
            String st = colStatus >= 0 && colStatus < r.size() ? r.get(colStatus) : "";
            if ("ACTIVE".equalsIgnoreCase(st)) {
                active++;
            } else {
                other++;
            }
        }
        bars.add(new BarMetric("Total Rows", data.rows().size(), String.valueOf(data.rows().size()), Color.web(FxTheme.RED)));
        bars.add(new BarMetric("ACTIVE Status", active, String.valueOf(active), Color.web(FxTheme.GREEN)));
        bars.add(new BarMetric("Other Status", other, String.valueOf(other), Color.web(FxTheme.GOLD)));
        return bars;
    }

    private void paintChart() {
        double w = chartCanvas.getWidth();
        double h = chartCanvas.getHeight();
        GraphicsContext gc = chartCanvas.getGraphicsContext2D();
        gc.setFill(Color.web(FxTheme.CREAM_BG));
        gc.fillRect(0, 0, w, h);

        gc.setFill(Color.web(FxTheme.HEADER_BG));
        gc.setFont(FxFonts.uiSemiBold(12));
        gc.fillText("Report Breakdown", 12, 20);

        if (currentMetrics.isEmpty()) {
            gc.setFill(Color.web(FxTheme.MUTED_INK));
            gc.setFont(FxFonts.ui(12));
            gc.fillText("Generate a report to view metric bars", 12, 48);
            return;
        }
        long maxVal = 1;
        for (BarMetric m : currentMetrics) {
            if (m.value() > maxVal) {
                maxVal = m.value();
            }
        }
        double y = 34;
        double trackX = 130;
        double barMaxW = Math.max(80, w - trackX - 88);
        for (BarMetric m : currentMetrics) {
            gc.setFill(Color.web(FxTheme.SIDEBAR_BG));
            gc.setFont(FxFonts.ui(11.5));
            gc.fillText(m.label(), 12, y + 13);

            gc.setFill(Color.web("#E6DAC4"));
            gc.fillRoundRect(trackX, y, barMaxW, 18, 3, 3);

            double bw = m.value() == 0 ? 0 : Math.max(6, barMaxW * ((double) m.value() / maxVal));
            gc.setFill(m.color());
            gc.fillRoundRect(trackX, y, bw, 18, 3, 3);

            gc.setFill(Color.web(FxTheme.HEADER_BG));
            gc.setFont(FxFonts.uiSemiBold(11));
            gc.fillText(m.display(), trackX + barMaxW + 8, y + 13);
            y += 36;
        }
    }

    private void chooseAndExportCsv() {
        if (csvExportInFlight) {
            return;
        }
        ReportGenerator<?> gen = selectedGenerator();
        if (gen == null) {
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export Report CSV");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV File (*.csv)", "*.csv"));
        String slug = gen.getReportTitle().toLowerCase().replaceAll("[^a-z0-9]+", "-");
        chooser.setInitialFileName("tibeb-" + slug + ".csv");
        File chosen = chooser.showSaveDialog(FxAdminUi.windowOf(this));
        if (chosen == null) {
            return;
        }
        Path dest = chosen.toPath();
        if (!dest.getFileName().toString().toLowerCase().endsWith(".csv")) {
            dest = dest.resolveSibling(dest.getFileName() + ".csv");
        }
        exportCsvToPath(gen, dest, true);
    }

    public void exportCsvToPath(ReportGenerator<?> gen, Path destinationFile, boolean showDialog) {
        if (csvExportInFlight) {
            return;
        }
        String actionLabel = "Exporting CSV report";
        ReportFilter filter = captureFilterOnFx(actionLabel);
        if (filter == null) {
            return;
        }
        csvExportInFlight = true;
        exportCsvButton.setDisable(true);
        FxAsyncRunner.run(this, actionLabel,
                () -> reportService.exportCsv(gen, filter, destinationFile),
                written -> {
                    if (showDialog) {
                        FxDialogs.showMessage(FxAdminUi.windowOf(this), "CSV Export Complete",
                                "CSV report exported cleanly (UTF-8, formula-safe):\n" + written,
                                FxTheme.BannerKind.SUCCESS);
                    }
                },
                statusSink,
                onSessionChanged,
                () -> {
                    csvExportInFlight = false;
                    exportCsvButton.setDisable(!hasReportData);
                });
    }

    private ReportFilter captureFilterOnFx(String actionLabel) {
        try {
            return buildFilter();
        } catch (RuntimeException ex) {
            if (statusSink != null) {
                statusSink.accept("Attention needed: " + actionLabel);
            }
            FxDialogs.handleError(FxAdminUi.windowOf(this), actionLabel, ex, onSessionChanged);
            return null;
        }
    }

    public void loadAdmins() {
        FxAsyncRunner.run(this, "Loading administrator accounts",
                authService::listAdministrators,
                list -> {
                    this.admins = list == null ? List.of() : List.copyOf(list);
                    adminTable.getItems().setAll(this.admins);
                    onAdminSelected(adminTable.getSelectionModel().getSelectedItem());
                },
                statusSink,
                onSessionChanged);
        loadUsers();
    }

    public void loadUsers() {
        FxAsyncRunner.run(this, "Loading registered users",
                authService::listUsers,
                list -> {
                    this.users = list == null ? List.of() : List.copyOf(list);
                    userTable.getItems().setAll(this.users);
                    onUserSelected(userTable.getSelectionModel().getSelectedItem());
                },
                statusSink,
                onSessionChanged);
    }

    private void onAdminSelected(AdminSummary admin) {
        if (admin == null) {
            selectedAdmin = null;
            editFullNameField.clear();
            editEmailField.clear();
            updateProfileButton.setDisable(true);
            toggleActiveButton.setText("Activate / Deactivate");
            toggleActiveButton.setDisable(true);
            return;
        }
        selectedAdmin = admin;
        editFullNameField.setText(admin.fullName());
        editEmailField.setText(admin.email() != null ? admin.email() : "");
        updateProfileButton.setDisable(false);
        toggleActiveButton.setText(admin.active() ? "Deactivate Admin" : "Activate Admin");
        toggleActiveButton.setDisable(false);
    }

    private void onUserSelected(UserSummary user) {
        selectedUser = user;
        if (user == null) {
            toggleUserActiveButton.setText("Activate / Deactivate User");
            toggleUserActiveButton.setDisable(true);
        } else {
            toggleUserActiveButton.setText(user.active() ? "Deactivate User" : "Activate User");
            toggleUserActiveButton.setDisable(false);
        }
    }

    public void createAdmin() {
        if (createAdminButton.isDisabled()) {
            return;
        }
        String email = newEmailField.getText();
        String fullName = newFullNameField.getText();
        char[] pw = newPasswordField.getText().toCharArray();
        char[] confirm = confirmPasswordField.getText().toCharArray();
        FxTheme.clearMaskedPassword(newPasswordField);
        FxTheme.clearMaskedPassword(confirmPasswordField);
        if (!Arrays.equals(pw, confirm)) {
            Arrays.fill(pw, '\0');
            Arrays.fill(confirm, '\0');
            FxDialogs.handleError(FxAdminUi.windowOf(this), "Create Administrator",
                    new ValidationException("Password and confirmation do not match."), onSessionChanged);
            return;
        }
        Arrays.fill(confirm, '\0');
        createAdminButton.setDisable(true);
        FxAsyncRunner.run(this, "Creating administrator",
                () -> {
                    try {
                        return authService.createAdministratorWithEmail(fullName, email, pw);
                    } finally {
                        Arrays.fill(pw, '\0');
                    }
                },
                created -> {
                    newEmailField.clear();
                    newFullNameField.clear();
                    loadAdmins();
                },
                statusSink,
                onSessionChanged,
                () -> createAdminButton.setDisable(false));
    }

    public void updateSelectedProfile() {
        if (selectedAdmin == null || updateProfileButton.isDisabled()) {
            return;
        }
        long id = selectedAdmin.id();
        String newName = editFullNameField.getText();
        String newEmail = editEmailField.getText();
        updateProfileButton.setDisable(true);
        toggleActiveButton.setDisable(true);
        FxAsyncRunner.run(this, "Updating administrator profile",
                () -> authService.updateAdminDetails(id, newName, newEmail),
                updated -> {
                    onSessionChanged.run();
                    loadAdmins();
                },
                statusSink,
                onSessionChanged,
                () -> {
                    boolean hasSel = selectedAdmin != null;
                    updateProfileButton.setDisable(!hasSel);
                    toggleActiveButton.setDisable(!hasSel);
                });
    }

    public void toggleSelectedActive() {
        if (selectedAdmin == null || toggleActiveButton.isDisabled()) {
            return;
        }
        long id = selectedAdmin.id();
        boolean nextActive = !selectedAdmin.active();
        updateProfileButton.setDisable(true);
        toggleActiveButton.setDisable(true);
        FxAsyncRunner.run(this, nextActive ? "Activating administrator" : "Deactivating administrator",
                () -> authService.setAdminActive(id, nextActive),
                updated -> {
                    onSessionChanged.run();
                    if (authService.getCurrentAdmin().isPresent()) {
                        loadAdmins();
                    }
                },
                statusSink,
                onSessionChanged,
                () -> {
                    boolean hasSel = selectedAdmin != null;
                    updateProfileButton.setDisable(!hasSel);
                    toggleActiveButton.setDisable(!hasSel);
                });
    }

    public void toggleSelectedUserActive() {
        if (selectedUser == null || toggleUserActiveButton.isDisabled()) {
            return;
        }
        long id = selectedUser.id();
        boolean nextActive = !selectedUser.active();
        toggleUserActiveButton.setDisable(true);
        FxAsyncRunner.run(this, nextActive ? "Activating user" : "Deactivating user",
                () -> authService.setUserActive(id, nextActive),
                updated -> loadUsers(),
                statusSink,
                onSessionChanged,
                () -> toggleUserActiveButton.setDisable(selectedUser == null));
    }

    private void chooseAndCreateBackup() {
        if (backupOrRestoreInFlight) {
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Create TIBEB SQLite Backup");
        if (backupsDirectory.toFile().isDirectory()) {
            chooser.setInitialDirectory(backupsDirectory.toFile());
        }
        String ts = DateTimeFormatter.ofPattern("yyyyMMdd").format(LocalDate.now());
        chooser.setInitialFileName("tibeb-backup-" + ts + ".db");
        File chosen = chooser.showSaveDialog(FxAdminUi.windowOf(this));
        if (chosen == null) {
            return;
        }
        createBackupToPath(chosen.toPath(), true);
    }

    public void createBackupToPath(Path destinationFile, boolean showDialog) {
        if (backupOrRestoreInFlight) {
            return;
        }
        setBackupButtonsBusy(true);
        FxAsyncRunner.run(this, "Creating WAL-safe backup",
                () -> backupService.createBackup(destinationFile),
                created -> {
                    if (showDialog) {
                        FxDialogs.showMessage(FxAdminUi.windowOf(this), "Backup Complete",
                                "Verified database backup created:\n" + created, FxTheme.BannerKind.SUCCESS);
                    }
                },
                statusSink,
                onSessionChanged,
                () -> setBackupButtonsBusy(false));
    }

    private void chooseAndRestoreBackup() {
        if (backupOrRestoreInFlight) {
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Select TIBEB Backup File to Restore");
        if (backupsDirectory.toFile().isDirectory()) {
            chooser.setInitialDirectory(backupsDirectory.toFile());
        }
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("SQLite Database Backup (*.db)", "*.db"));
        File file = chooser.showOpenDialog(FxAdminUi.windowOf(this));
        if (file == null) {
            return;
        }
        boolean confirmed = FxDialogs.confirmWarning(
                FxAdminUi.windowOf(this),
                "Confirm Database Restore",
                "Restore TIBEB database from:\n" + file.getAbsolutePath()
                        + "\n\nAn automatic safety snapshot of the current database will be saved before swapping.\n"
                        + "If your account is absent or inactive in the restored database, you will be returned safely to Visitor Mode.",
                "Restore Database");
        if (!confirmed) {
            return;
        }
        restoreBackupFromPath(file.toPath(), true);
    }

    public void restoreBackupFromPath(Path candidateFile, boolean showDialog) {
        if (backupOrRestoreInFlight) {
            return;
        }
        setBackupButtonsBusy(true);
        FxAsyncRunner.run(this, "Restoring database backup",
                () -> {
                    backupService.restoreBackup(candidateFile);
                    return Boolean.TRUE;
                },
                ok -> {
                    onSessionChanged.run();
                    if (authService.getCurrentAdmin().isPresent()) {
                        refreshData();
                    }
                    if (showDialog) {
                        String sessionNote = authService.getCurrentAdmin().isPresent()
                                ? "Administrator session revalidated in restored database."
                                : "Returned cleanly to Visitor Mode after restore.";
                        FxDialogs.showMessage(FxAdminUi.windowOf(this), "Restore Complete",
                                "Database restored successfully.\n" + sessionNote, FxTheme.BannerKind.SUCCESS);
                    }
                },
                statusSink,
                onSessionChanged,
                () -> setBackupButtonsBusy(false));
    }

    private void setBackupButtonsBusy(boolean busy) {
        this.backupOrRestoreInFlight = busy;
        createBackupButton.setDisable(busy);
        restoreBackupButton.setDisable(busy);
    }

    private ReportFilter buildFilter() {
        String fromTxt = fromDateField.getText().trim();
        String toTxt = toDateField.getText().trim();
        LocalDate from = fromTxt.isEmpty() ? null : FxTheme.parseIsoDate(fromTxt, "From date");
        LocalDate to = toTxt.isEmpty() ? null : FxTheme.parseIsoDate(toTxt, "To date");
        String st = saleStatusCombo.getValue();
        SaleRecordStatus status = "RECORDED".equals(st) ? SaleRecordStatus.RECORDED
                : ("VOIDED".equals(st) ? SaleRecordStatus.VOIDED : null);
        return new ReportFilter(from, to, status);
    }

    private ReportGenerator<?> selectedGenerator() {
        ComboItem<ReportGenerator<?>> sel = generatorCombo.getValue();
        return sel != null ? sel.value() : null;
    }

    private static Label boldLabel(String text) {
        Label l = new Label(text);
        l.setStyle("-fx-font-weight: 600;");
        return l;
    }

    public record BarMetric(String label, long value, String display, Color color) {
    }
}
