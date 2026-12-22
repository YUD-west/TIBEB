package com.tibeb.ui;

import com.tibeb.domain.SaleRecordStatus;
import com.tibeb.domain.ValidationException;
import com.tibeb.service.AdminSummary;
import com.tibeb.service.AuthService;
import com.tibeb.service.BackupService;
import com.tibeb.service.ReportFilter;
import com.tibeb.service.ReportGenerator;
import com.tibeb.service.ReportService;
import com.tibeb.service.ReportTableData;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.File;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/**
 * Functionality #10: Administrator Reports, CSV Export, Account Management, and WAL Backup & Restore.
 */
public class AdminReportsPanel extends JPanel implements TibebView {

    private final ReportService reportService;
    private final AuthService authService;
    private final BackupService backupService;
    private final Path databasePath;
    private final Path backupsDirectory;
    private final Consumer<String> statusSink;
    private final Runnable onSessionChanged;

    final JTabbedPane tabs = new JTabbedPane();

    // Tab 1: Reports & CSV
    final JComboBox<ComboItem<ReportGenerator<?>>> generatorCombo = new JComboBox<>();
    final JTextField fromDateField = new JTextField(10);
    final JTextField toDateField = new JTextField(10);
    final JComboBox<String> saleStatusCombo = new JComboBox<>(new String[]{"ALL", "RECORDED", "VOIDED"});
    final JButton generateReportButton = TibebTheme.createPrimaryButton("Generate Report");
    final JButton exportCsvButton = TibebTheme.createGoldButton("Export CSV...");
    final DefaultTableModel reportModel = new DefaultTableModel() {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    final JTable reportTable = new JTable(reportModel);
    final JTextArea summaryArea = new JTextArea(4, 30);
    final AnimatedSummaryBarChart chartPanel = new AnimatedSummaryBarChart();
    private long reportGeneration;
    private boolean hasReportData;
    private boolean csvExportInFlight;

    // Tab 2: Admin Accounts
    final DefaultTableModel adminModel = new DefaultTableModel(
            new String[]{"ID", "Username", "Full Name", "Status", "Failed Logins", "Locked Until"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    final JTable adminTable = new JTable(adminModel);
    final JTextField newUsernameField = new JTextField(18);
    final JTextField newFullNameField = new JTextField(18);
    final JPasswordField newPasswordField = new JPasswordField(18);
    final JPasswordField confirmPasswordField = new JPasswordField(18);
    final JTextField editFullNameField = new JTextField(18);
    final JButton createAdminButton = TibebTheme.createPrimaryButton("Create Administrator");
    final JButton updateProfileButton = TibebTheme.createGoldButton("Save Full Name");
    final JButton toggleActiveButton = TibebTheme.createSecondaryButton("Activate / Deactivate");
    final JButton changeMyPasswordButton = TibebTheme.createSecondaryButton("Change My Password...");
    private List<AdminSummary> admins = List.of();
    private AdminSummary selectedAdmin;

    // Tab 3: Backup & Restore
    final JLabel dbPathLabel = new JLabel();
    final JButton createBackupButton = TibebTheme.createPrimaryButton("Create Database Backup...");
    final JButton restoreBackupButton = TibebTheme.createDangerButton("Restore Database Backup...");
    final JTextArea backupInfoArea = new JTextArea(8, 36);
    private boolean backupOrRestoreInFlight;

    public AdminReportsPanel(ReportService reportService,
                             AuthService authService,
                             BackupService backupService,
                             Path databasePath,
                             Path backupsDirectory,
                             Consumer<String> statusSink,
                             Runnable onSessionChanged) {
        this.reportService = reportService;
        this.authService = authService;
        this.backupService = backupService;
        this.databasePath = databasePath;
        this.backupsDirectory = backupsDirectory;
        this.statusSink = statusSink;
        this.onSessionChanged = onSessionChanged;

        setLayout(new BorderLayout(0, 10));
        setBackground(TibebTheme.IVORY);
        setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
        add(TibebTheme.createScreenTitle(
                "Administration, Reports & Backups",
                "Functionality #10 — Polymorphic reports, formula-safe CSV export, administrator accounts, and WAL-safe backup/restore"),
                BorderLayout.NORTH);

        tabs.addTab("Reports & CSV Export", buildReportsTab());
        tabs.addTab("Administrator Accounts", buildAdminsTab());
        tabs.addTab("Backup & Restore", buildBackupTab());
        add(tabs, BorderLayout.CENTER);
    }

    private JPanel buildReportsTab() {
        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(8, 4, 4, 4));

        JPanel filterCard = TibebTheme.createCardPanel("Report Selection & Date/Status Filter");
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        bar.setOpaque(false);
        bar.add(new JLabel("Report:"));
        bar.add(generatorCombo);
        bar.add(new JLabel("From (YYYY-MM-DD):"));
        bar.add(fromDateField);
        bar.add(new JLabel("To (YYYY-MM-DD):"));
        bar.add(toDateField);
        bar.add(new JLabel("Sale Status:"));
        bar.add(saleStatusCombo);
        bar.add(generateReportButton);
        bar.add(exportCsvButton);
        filterCard.add(bar, BorderLayout.CENTER);

        JLabel scopeNote = new JLabel("Note: Date & Sale Status filters apply to Sales & Earnings Report; Registry/Product/Category reports return all-time cumulative snapshots.");
        scopeNote.setFont(TibebTheme.FONT_SMALL);
        scopeNote.setForeground(TibebTheme.MUTED_SLATE);
        filterCard.add(scopeNote, BorderLayout.SOUTH);
        panel.add(filterCard, BorderLayout.NORTH);

        TibebTheme.styleTable(reportTable);
        JPanel tableCard = TibebTheme.createCardPanel("Report Data");
        tableCard.add(TibebTheme.wrapScroll(reportTable), BorderLayout.CENTER);

        summaryArea.setEditable(false);
        summaryArea.setFont(TibebTheme.FONT_MONO);
        JPanel summaryCard = TibebTheme.createCardPanel("Report Summary & Live Metric Chart");
        summaryCard.add(TibebTheme.wrapScroll(summaryArea), BorderLayout.CENTER);
        summaryCard.add(chartPanel, BorderLayout.EAST);

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tableCard, summaryCard);
        split.setResizeWeight(0.62);
        split.setBorder(null);
        split.setOpaque(false);
        panel.add(split, BorderLayout.CENTER);

        exportCsvButton.setEnabled(false);
        generateReportButton.addActionListener(e -> runSelectedReport());
        exportCsvButton.addActionListener(e -> chooseAndExportCsv());
        return panel;
    }

    private JPanel buildAdminsTab() {
        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(8, 4, 4, 4));

        TibebTheme.styleTable(adminTable);
        adminTable.getColumnModel().getColumn(0).setMaxWidth(50);
        adminTable.getColumnModel().getColumn(3).setCellRenderer(new TibebTheme.StatusBadgeRenderer());
        JPanel listCard = TibebTheme.createCardPanel("Administrator Accounts");
        listCard.add(TibebTheme.wrapScroll(adminTable), BorderLayout.CENTER);

        JPanel rightCard = TibebTheme.createCardPanel("Account Actions");
        JPanel forms = new JPanel(new GridBagLayout());
        forms.setOpaque(false);
        int r = 0;
        addRow(forms, r++, "Selected Full Name:", editFullNameField);
        addRow(forms, r++, "New Username *:", newUsernameField);
        addRow(forms, r++, "New Full Name *:", newFullNameField);
        addRow(forms, r++, "New Password (12+) *:", newPasswordField);
        addRow(forms, r, "Confirm Password *:", confirmPasswordField);
        rightCard.add(forms, BorderLayout.CENTER);

        JPanel btnBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 4));
        btnBar.setOpaque(false);
        btnBar.add(changeMyPasswordButton);
        btnBar.add(updateProfileButton);
        btnBar.add(toggleActiveButton);
        btnBar.add(createAdminButton);
        rightCard.add(btnBar, BorderLayout.SOUTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, listCard, rightCard);
        split.setResizeWeight(0.56);
        split.setBorder(null);
        split.setOpaque(false);
        panel.add(split, BorderLayout.CENTER);

        adminTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                onAdminSelected();
            }
        });
        createAdminButton.addActionListener(e -> createAdmin());
        updateProfileButton.addActionListener(e -> updateSelectedProfile());
        toggleActiveButton.addActionListener(e -> toggleSelectedActive());
        changeMyPasswordButton.addActionListener(e -> {
            if (AuthDialogs.showChangePassword(SwingUtilities.getWindowAncestor(this),
                    authService, statusSink, onSessionChanged)) {
                onSessionChanged.run();
                loadAdmins();
            }
        });
        updateProfileButton.setEnabled(false);
        toggleActiveButton.setEnabled(false);
        return panel;
    }

    private JPanel buildBackupTab() {
        JPanel panel = new JPanel(new BorderLayout(0, 12));
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(8, 4, 4, 4));

        JPanel card = TibebTheme.createCardPanel("Offline SQLite WAL-Safe Backup & Verified Restore");
        dbPathLabel.setFont(TibebTheme.FONT_BOLD);
        dbPathLabel.setForeground(TibebTheme.FOREST_GREEN);
        dbPathLabel.setText("Active Database: " + databasePath
                + "   |   Default Backups Folder: " + backupsDirectory);
        card.add(dbPathLabel, BorderLayout.NORTH);

        backupInfoArea.setEditable(false);
        backupInfoArea.setFont(TibebTheme.FONT_BODY);
        backupInfoArea.setLineWrap(true);
        backupInfoArea.setWrapStyleWord(true);
        backupInfoArea.setText(
                "Backup Policy:\n"
                        + "- Checkpoints SQLite WAL strictly before copying via VACUUM INTO.\n"
                        + "- Validates PRAGMA integrity_check == ok, matching user_version, and all 8 core tables.\n\n"
                        + "Restore Policy:\n"
                        + "- Validates candidate backup file read-only before touching the live database.\n"
                        + "- Creates an automatic pre-restore safety snapshot inside the backups folder.\n"
                        + "- Automatically revalidates your active administrator session against the restored database; if your account does not match cleanly or is inactive/missing, TIBEB returns safely to Visitor Mode.");
        card.add(TibebTheme.wrapScroll(backupInfoArea), BorderLayout.CENTER);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        btns.setOpaque(false);
        btns.add(createBackupButton);
        btns.add(restoreBackupButton);
        card.add(btns, BorderLayout.SOUTH);

        panel.add(card, BorderLayout.CENTER);

        createBackupButton.addActionListener(e -> chooseAndCreateBackup());
        restoreBackupButton.addActionListener(e -> chooseAndRestoreBackup());
        return panel;
    }

    @Override
    public void refreshData() {
        ReportGenerator<?> prev = selectedGenerator();
        String prevTitle = prev != null ? prev.getReportTitle() : null;
        AsyncTaskRunner.run(this, "Loading report generators",
                reportService::getGenerators,
                gens -> {
                    generatorCombo.removeAllItems();
                    for (ReportGenerator<?> gen : gens) {
                        generatorCombo.addItem(new ComboItem<>(null, gen.getReportTitle(), gen));
                    }
                    if (prevTitle != null) {
                        for (int i = 0; i < generatorCombo.getItemCount(); i++) {
                            if (prevTitle.equals(generatorCombo.getItemAt(i).label())) {
                                generatorCombo.setSelectedIndex(i);
                                break;
                            }
                        }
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
        ReportFilter filter = captureFilterOnEdt(actionLabel);
        if (filter == null) {
            return;
        }
        long reqGen = ++reportGeneration;
        AsyncTaskRunner.run(this, actionLabel,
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
        reportModel.setColumnIdentifiers(data.headers().toArray());
        reportModel.setRowCount(0);
        for (List<String> row : data.rows()) {
            reportModel.addRow(row.toArray());
        }
        summaryArea.setText(String.join(System.lineSeparator(), data.summaryLines()));
        summaryArea.setCaretPosition(0);
        hasReportData = true;
        exportCsvButton.setEnabled(!csvExportInFlight);
        chartPanel.setMetrics(buildChartMetrics(data));
    }

    List<AnimatedSummaryBarChart.BarMetric> buildChartMetrics(ReportTableData data) {
        String title = data.title();
        List<AnimatedSummaryBarChart.BarMetric> bars = new ArrayList<>();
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
            bars.add(new AnimatedSummaryBarChart.BarMetric("Recorded Sales", recorded, recorded + " row(s)", TibebTheme.DEEP_MOSS));
            bars.add(new AnimatedSummaryBarChart.BarMetric("Voided Sales", voided, voided + " row(s)", TibebTheme.ALERT_CRIMSON));
            bars.add(new AnimatedSummaryBarChart.BarMetric("Total Ledger Rows", data.rows().size(), data.rows().size() + " row(s)", TibebTheme.HERITAGE_GOLD));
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
        bars.add(new AnimatedSummaryBarChart.BarMetric("Total Rows", data.rows().size(), String.valueOf(data.rows().size()), TibebTheme.FOREST_GREEN));
        bars.add(new AnimatedSummaryBarChart.BarMetric("ACTIVE Status", active, String.valueOf(active), TibebTheme.DEEP_MOSS));
        bars.add(new AnimatedSummaryBarChart.BarMetric("Other Status", other, String.valueOf(other), TibebTheme.HERITAGE_GOLD));
        return bars;
    }

    private void chooseAndExportCsv() {
        if (csvExportInFlight) {
            return;
        }
        ReportGenerator<?> gen = selectedGenerator();
        if (gen == null) {
            return;
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Export Report CSV");
        chooser.setFileFilter(new FileNameExtensionFilter("CSV File (*.csv)", "csv"));
        String slug = gen.getReportTitle().toLowerCase().replaceAll("[^a-z0-9]+", "-");
        chooser.setSelectedFile(new File("tibeb-" + slug + ".csv"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path dest = chooser.getSelectedFile().toPath();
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
        ReportFilter filter = captureFilterOnEdt(actionLabel);
        if (filter == null) {
            return;
        }
        csvExportInFlight = true;
        exportCsvButton.setEnabled(false);
        AsyncTaskRunner.run(this, actionLabel,
                () -> reportService.exportCsv(gen, filter, destinationFile),
                written -> {
                    if (showDialog) {
                        JOptionPane.showMessageDialog(this,
                                "CSV report exported cleanly (UTF-8, formula-safe):\n" + written,
                                "CSV Export Complete", JOptionPane.INFORMATION_MESSAGE);
                    }
                },
                statusSink,
                onSessionChanged,
                () -> {
                    csvExportInFlight = false;
                    exportCsvButton.setEnabled(hasReportData);
                });
    }

    private ReportFilter captureFilterOnEdt(String actionLabel) {
        try {
            return buildFilter();
        } catch (RuntimeException ex) {
            if (statusSink != null) {
                statusSink.accept("Attention needed: " + actionLabel);
            }
            UiErrorHandler.handle(this, actionLabel, ex, onSessionChanged);
            return null;
        }
    }

    private void loadAdmins() {
        AsyncTaskRunner.run(this, "Loading administrator accounts",
                authService::listAdministrators,
                list -> {
                    this.admins = list == null ? List.of() : List.copyOf(list);
                    adminModel.setRowCount(0);
                    for (AdminSummary a : this.admins) {
                        adminModel.addRow(new Object[]{
                                a.id(),
                                a.username(),
                                a.fullName(),
                                a.active() ? "ACTIVE" : "INACTIVE",
                                a.failedLoginAttempts(),
                                a.lockedUntil() == null ? "" : a.lockedUntil().toString()
                        });
                    }
                    onAdminSelected();
                },
                statusSink,
                onSessionChanged);
    }

    private void onAdminSelected() {
        int idx = adminTable.getSelectedRow();
        if (idx < 0 || idx >= admins.size()) {
            selectedAdmin = null;
            editFullNameField.setText("");
            updateProfileButton.setEnabled(false);
            toggleActiveButton.setEnabled(false);
            return;
        }
        selectedAdmin = admins.get(idx);
        editFullNameField.setText(selectedAdmin.fullName());
        updateProfileButton.setEnabled(true);
        toggleActiveButton.setEnabled(true);
    }

    void createAdmin() {
        if (!createAdminButton.isEnabled()) {
            return;
        }
        String username = newUsernameField.getText();
        String fullName = newFullNameField.getText();
        char[] pw = newPasswordField.getPassword();
        char[] confirm = confirmPasswordField.getPassword();
        newPasswordField.setText("");
        confirmPasswordField.setText("");
        if (!Arrays.equals(pw, confirm)) {
            TibebTheme.clearChars(pw, confirm);
            UiErrorHandler.handle(this, "Create Administrator",
                    new ValidationException("Password and confirmation do not match."), onSessionChanged);
            return;
        }
        TibebTheme.clearChars(confirm);
        createAdminButton.setEnabled(false);
        AsyncTaskRunner.run(this, "Creating administrator",
                () -> {
                    try {
                        return authService.createAdministrator(username, fullName, pw);
                    } finally {
                        TibebTheme.clearChars(pw);
                    }
                },
                created -> {
                    newUsernameField.setText("");
                    newFullNameField.setText("");
                    loadAdmins();
                },
                statusSink,
                onSessionChanged,
                () -> createAdminButton.setEnabled(true));
    }

    void updateSelectedProfile() {
        if (selectedAdmin == null || !updateProfileButton.isEnabled()) {
            return;
        }
        long id = selectedAdmin.id();
        String newName = editFullNameField.getText();
        updateProfileButton.setEnabled(false);
        toggleActiveButton.setEnabled(false);
        AsyncTaskRunner.run(this, "Updating administrator profile",
                () -> authService.updateAdminProfile(id, newName),
                updated -> {
                    onSessionChanged.run();
                    loadAdmins();
                },
                statusSink,
                onSessionChanged,
                () -> {
                    boolean hasSel = selectedAdmin != null;
                    updateProfileButton.setEnabled(hasSel);
                    toggleActiveButton.setEnabled(hasSel);
                });
    }

    void toggleSelectedActive() {
        if (selectedAdmin == null || !toggleActiveButton.isEnabled()) {
            return;
        }
        long id = selectedAdmin.id();
        boolean nextActive = !selectedAdmin.active();
        updateProfileButton.setEnabled(false);
        toggleActiveButton.setEnabled(false);
        AsyncTaskRunner.run(this, nextActive ? "Activating administrator" : "Deactivating administrator",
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
                    updateProfileButton.setEnabled(hasSel);
                    toggleActiveButton.setEnabled(hasSel);
                });
    }

    private void chooseAndCreateBackup() {
        if (backupOrRestoreInFlight) {
            return;
        }
        JFileChooser chooser = new JFileChooser(backupsDirectory.toFile());
        chooser.setDialogTitle("Create TIBEB SQLite Backup");
        String ts = DateTimeFormatter.ofPattern("yyyyMMdd").format(LocalDate.now());
        chooser.setSelectedFile(backupsDirectory
                .resolve("tibeb-backup-" + ts + ".db").toFile());
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        createBackupToPath(chooser.getSelectedFile().toPath(), true);
    }

    public void createBackupToPath(Path destinationFile, boolean showDialog) {
        if (backupOrRestoreInFlight) {
            return;
        }
        setBackupButtonsBusy(true);
        AsyncTaskRunner.run(this, "Creating WAL-safe backup",
                () -> backupService.createBackup(destinationFile),
                created -> {
                    if (showDialog) {
                        JOptionPane.showMessageDialog(this,
                                "Verified database backup created:\n" + created,
                                "Backup Complete", JOptionPane.INFORMATION_MESSAGE);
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
        JFileChooser chooser = new JFileChooser(backupsDirectory.toFile());
        chooser.setDialogTitle("Select TIBEB Backup File to Restore");
        chooser.setFileFilter(new FileNameExtensionFilter("SQLite Database Backup (*.db)", "db"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File file = chooser.getSelectedFile();
        int confirm = JOptionPane.showConfirmDialog(this,
                "Restore TIBEB database from:\n" + file.getAbsolutePath()
                        + "\n\nAn automatic safety snapshot of the current database will be saved before swapping.\n"
                        + "If your account is absent or inactive in the restored database, you will be returned safely to Visitor Mode.",
                "Confirm Database Restore", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }
        restoreBackupFromPath(file.toPath(), true);
    }

    public void restoreBackupFromPath(Path candidateFile, boolean showDialog) {
        if (backupOrRestoreInFlight) {
            return;
        }
        setBackupButtonsBusy(true);
        AsyncTaskRunner.run(this, "Restoring database backup",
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
                        JOptionPane.showMessageDialog(this,
                                "Database restored successfully.\n" + sessionNote,
                                "Restore Complete", JOptionPane.INFORMATION_MESSAGE);
                    }
                },
                statusSink,
                onSessionChanged,
                () -> setBackupButtonsBusy(false));
    }

    private void setBackupButtonsBusy(boolean busy) {
        this.backupOrRestoreInFlight = busy;
        createBackupButton.setEnabled(!busy);
        restoreBackupButton.setEnabled(!busy);
    }

    private ReportFilter buildFilter() {
        String fromTxt = fromDateField.getText().trim();
        String toTxt = toDateField.getText().trim();
        LocalDate from = fromTxt.isEmpty() ? null : TibebTheme.parseIsoDate(fromTxt, "From date");
        LocalDate to = toTxt.isEmpty() ? null : TibebTheme.parseIsoDate(toTxt, "To date");
        String st = (String) saleStatusCombo.getSelectedItem();
        SaleRecordStatus status = "RECORDED".equals(st) ? SaleRecordStatus.RECORDED
                : ("VOIDED".equals(st) ? SaleRecordStatus.VOIDED : null);
        return new ReportFilter(from, to, status);
    }

    private ReportGenerator<?> selectedGenerator() {
        Object sel = generatorCombo.getSelectedItem();
        if (sel instanceof ComboItem<?> ci && ci.value() instanceof ReportGenerator<?> gen) {
            return gen;
        }
        return null;
    }

    private static void addRow(JPanel panel, int row, String labelText, java.awt.Component comp) {
        GridBagConstraints lg = new GridBagConstraints();
        lg.gridx = 0;
        lg.gridy = row;
        lg.anchor = GridBagConstraints.WEST;
        lg.insets = new Insets(5, 4, 5, 10);
        JLabel l = new JLabel(labelText);
        l.setFont(TibebTheme.FONT_BOLD);
        panel.add(l, lg);

        GridBagConstraints fg = new GridBagConstraints();
        fg.gridx = 1;
        fg.gridy = row;
        fg.weightx = 1.0;
        fg.fill = GridBagConstraints.HORIZONTAL;
        fg.insets = new Insets(5, 0, 5, 4);
        panel.add(comp, fg);
    }
}
