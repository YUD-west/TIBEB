package com.tibeb.ui;

import com.tibeb.domain.ArchivalStatus;
import com.tibeb.domain.Artisan;
import com.tibeb.service.ArtisanService;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.List;
import java.util.function.Consumer;

/**
 * Functionality #1: Administrator Artisan Registration and Management.
 */
public class ArtisansPanel extends JPanel implements TibebView {

    private final ArtisanService artisanService;
    private final Consumer<String> statusSink;
    private final Runnable onAuthLost;

    final JComboBox<String> statusFilterCombo = new JComboBox<>(new String[]{"ALL", "ACTIVE", "ARCHIVED"});
    final DefaultTableModel tableModel;
    final JTable table;

    final JTextField codeField = new JTextField(16);
    final JButton suggestCodeButton = TibebTheme.createSecondaryButton("Suggest");
    final JTextField fullNameField = new JTextField(22);
    final JTextField regionField = new JTextField(18);
    final JTextField townField = new JTextField(18);
    final JTextField specialtyField = new JTextField(20);
    final JSpinner yearsSpinner = new JSpinner(new SpinnerNumberModel(0, 0, 100, 1));
    final JTextField contactField = new JTextField(22);
    final JTextArea bioArea = new JTextArea(4, 22);
    final JLabel selectionLabel = new JLabel("Creating New Artisan (blank code auto-generates ART-YYYY-NNNN)");

    final JButton registerButton = TibebTheme.createPrimaryButton("Register Artisan");
    final JButton updateButton = TibebTheme.createGoldButton("Save Changes");
    final JButton archiveButton = TibebTheme.createSecondaryButton("Archive");
    final JButton reactivateButton = TibebTheme.createSecondaryButton("Reactivate");
    final JButton deleteButton = TibebTheme.createDangerButton("Delete");
    final JButton clearButton = TibebTheme.createSecondaryButton("Clear");

    private List<Artisan> currentRows = List.of();
    private Artisan selectedArtisan;
    private boolean mutationInFlight;

    public ArtisansPanel(ArtisanService artisanService,
                         Consumer<String> statusSink,
                         Runnable onAuthLost) {
        this.artisanService = artisanService;
        this.statusSink = statusSink;
        this.onAuthLost = onAuthLost;

        setLayout(new BorderLayout(0, 10));
        setBackground(TibebTheme.IVORY);
        setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.add(TibebTheme.createScreenTitle(
                "Artisan Registry",
                "Functionality #1 — Register, update, archive, reactivate, and check duplicate artisan profiles"),
                BorderLayout.WEST);
        JPanel filterBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        filterBar.setOpaque(false);
        filterBar.add(new JLabel("Filter Status:"));
        filterBar.add(statusFilterCombo);
        top.add(filterBar, BorderLayout.EAST);
        add(top, BorderLayout.NORTH);

        tableModel = new DefaultTableModel(
                new String[]{"ID", "Code", "Full Name", "Region", "Town/Community", "Specialty", "Exp (yrs)", "Status"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        table = new JTable(tableModel);
        TibebTheme.styleTable(table);
        table.getColumnModel().getColumn(0).setMaxWidth(50);
        table.getColumnModel().getColumn(7).setCellRenderer(new TibebTheme.StatusBadgeRenderer());

        JPanel listCard = TibebTheme.createCardPanel("Registered Artisans");
        listCard.add(TibebTheme.wrapScroll(table), BorderLayout.CENTER);

        JPanel formCard = TibebTheme.createCardPanel("Artisan Profile Form");
        selectionLabel.setFont(TibebTheme.FONT_SMALL);
        selectionLabel.setForeground(TibebTheme.MUTED_SLATE);
        formCard.add(selectionLabel, BorderLayout.NORTH);

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        int row = 0;

        JPanel codeRow = new JPanel(new BorderLayout(6, 0));
        codeRow.setOpaque(false);
        codeRow.add(codeField, BorderLayout.CENTER);
        codeRow.add(suggestCodeButton, BorderLayout.EAST);

        addRow(form, row++, "Artisan Code:", codeRow);
        addRow(form, row++, "Full Name *:", fullNameField);
        addRow(form, row++, "Region *:", regionField);
        addRow(form, row++, "Town / Community:", townField);
        addRow(form, row++, "Craft Specialty *:", specialtyField);
        addRow(form, row++, "Years Experience:", yearsSpinner);
        addRow(form, row++, "Contact Info:", contactField);

        bioArea.setLineWrap(true);
        bioArea.setWrapStyleWord(true);
        JScrollPane bioScroll = TibebTheme.wrapScroll(bioArea);
        addRow(form, row, "Background Bio:", bioScroll);

        formCard.add(form, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 4));
        actions.setOpaque(false);
        actions.add(clearButton);
        actions.add(deleteButton);
        actions.add(reactivateButton);
        actions.add(archiveButton);
        actions.add(updateButton);
        actions.add(registerButton);
        formCard.add(actions, BorderLayout.SOUTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, listCard, formCard);
        split.setResizeWeight(0.56);
        split.setBorder(null);
        split.setOpaque(false);
        add(split, BorderLayout.CENTER);

        statusFilterCombo.addActionListener(e -> refreshData());
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                onRowSelected();
            }
        });
        suggestCodeButton.addActionListener(e -> suggestCode());
        clearButton.addActionListener(e -> clearForm());
        registerButton.addActionListener(e -> registerArtisan());
        updateButton.addActionListener(e -> updateArtisan());
        archiveButton.addActionListener(e -> changeStatus(true));
        reactivateButton.addActionListener(e -> changeStatus(false));
        deleteButton.addActionListener(e -> deleteArtisan());

        updateButtonStates();
    }

    @Override
    public void refreshData() {
        String filter = (String) statusFilterCombo.getSelectedItem();
        AsyncTaskRunner.run(this, "Loading artisans",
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
                    tableModel.setRowCount(0);
                    for (Artisan a : this.currentRows) {
                        tableModel.addRow(new Object[]{
                                a.getId(), a.getArtisanCode(), a.getFullName(), a.getRegion(),
                                a.getTownOrCommunity(), a.getCraftSpecialty(), a.getYearsExperience(),
                                a.getStatus().name()
                        });
                    }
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
        for (int i = 0; i < currentRows.size(); i++) {
            if (targetId.equals(currentRows.get(i).getId())) {
                table.setRowSelectionInterval(i, i);
                return;
            }
        }
        clearForm();
    }

    private void onRowSelected() {
        int idx = table.getSelectedRow();
        if (idx < 0 || idx >= currentRows.size()) {
            selectedArtisan = null;
            updateButtonStates();
            return;
        }
        Artisan a = currentRows.get(idx);
        selectedArtisan = a;
        codeField.setText(a.getArtisanCode());
        fullNameField.setText(a.getFullName());
        regionField.setText(a.getRegion());
        townField.setText(a.getTownOrCommunity());
        specialtyField.setText(a.getCraftSpecialty());
        yearsSpinner.setValue(a.getYearsExperience());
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
        registerButton.setEnabled(!mutationInFlight);
        updateButton.setEnabled(hasSel);
        deleteButton.setEnabled(hasSel);
        archiveButton.setEnabled(hasSel && selectedArtisan.getStatus() == ArchivalStatus.ACTIVE);
        reactivateButton.setEnabled(hasSel && selectedArtisan.getStatus() == ArchivalStatus.ARCHIVED);
    }

    void clearForm() {
        table.clearSelection();
        selectedArtisan = null;
        codeField.setText("");
        fullNameField.setText("");
        regionField.setText("");
        townField.setText("");
        specialtyField.setText("");
        yearsSpinner.setValue(0);
        contactField.setText("");
        bioArea.setText("");
        selectionLabel.setText("Creating New Artisan (blank code auto-generates ART-YYYY-NNNN)");
        updateButtonStates();
    }

    private void suggestCode() {
        AsyncTaskRunner.run(this, "Suggesting artisan code",
                artisanService::suggestNextArtisanCode,
                codeField::setText,
                statusSink,
                onAuthLost);
    }

    void registerArtisan() {
        if (mutationInFlight) {
            return;
        }
        String name = fullNameField.getText();
        String region = regionField.getText();
        setMutationBusy(true);
        AsyncTaskRunner.run(this, "Checking potential duplicate artisans",
                () -> artisanService.findPotentialDuplicates(name, region),
                dups -> {
                    if (!dups.isEmpty()) {
                        String names = dups.stream()
                                .map(a -> a.getFullName() + " (" + a.getArtisanCode() + ")")
                                .reduce((a, b) -> a + ", " + b)
                                .orElse("");
                        int choice = JOptionPane.showConfirmDialog(this,
                                "Similar artisan profile(s) already exist in " + region.trim() + ":\n" + names
                                        + "\n\nRegister as a distinct artisan record anyway?",
                                "Potential Duplicate Artisan Warning",
                                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                        if (choice != JOptionPane.YES_OPTION || mutationInFlight) {
                            return;
                        }
                    }
                    Artisan draft = buildDraft(null, ArchivalStatus.ACTIVE);
                    setMutationBusy(true);
                    AsyncTaskRunner.run(this, "Registering artisan",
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

    void updateArtisan() {
        if (mutationInFlight || selectedArtisan == null) {
            return;
        }
        Artisan draft = buildDraft(selectedArtisan.getId(), selectedArtisan.getStatus());
        setMutationBusy(true);
        AsyncTaskRunner.run(this, "Updating artisan",
                () -> artisanService.updateArtisan(draft),
                saved -> {
                    selectedArtisan = saved;
                    refreshData();
                },
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    void changeStatus(boolean archive) {
        if (mutationInFlight || selectedArtisan == null) {
            return;
        }
        long id = selectedArtisan.getId();
        setMutationBusy(true);
        AsyncTaskRunner.run(this, archive ? "Archiving artisan" : "Reactivating artisan",
                () -> archive ? artisanService.archiveArtisan(id) : artisanService.reactivateArtisan(id),
                saved -> {
                    selectedArtisan = saved;
                    refreshData();
                },
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    void deleteArtisan() {
        if (mutationInFlight || selectedArtisan == null) {
            return;
        }
        long id = selectedArtisan.getId();
        int confirm = JOptionPane.showConfirmDialog(this,
                "Delete artisan '" + selectedArtisan.getFullName() + "'?\n"
                        + "(Blocked automatically if products or stories still reference this artisan.)",
                "Confirm Artisan Deletion", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (confirm != JOptionPane.YES_OPTION || mutationInFlight) {
            return;
        }
        setMutationBusy(true);
        AsyncTaskRunner.run(this, "Deleting artisan",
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
        return new Artisan(
                id,
                codeField.getText(),
                fullNameField.getText(),
                regionField.getText(),
                townField.getText(),
                specialtyField.getText(),
                ((Number) yearsSpinner.getValue()).intValue(),
                bioArea.getText(),
                contactField.getText(),
                status,
                null,
                null);
    }

    private static void addRow(JPanel panel, int row, String labelText, java.awt.Component comp) {
        GridBagConstraints lg = new GridBagConstraints();
        lg.gridx = 0;
        lg.gridy = row;
        lg.anchor = GridBagConstraints.NORTHWEST;
        lg.insets = new Insets(5, 4, 5, 10);
        JLabel l = new JLabel(labelText);
        l.setFont(TibebTheme.FONT_BOLD);
        panel.add(l, lg);

        GridBagConstraints fg = new GridBagConstraints();
        fg.gridx = 1;
        fg.gridy = row;
        fg.weightx = 1.0;
        fg.fill = comp instanceof JScrollPane ? GridBagConstraints.BOTH : GridBagConstraints.HORIZONTAL;
        if (comp instanceof JScrollPane) {
            fg.weighty = 1.0;
        }
        fg.insets = new Insets(5, 0, 5, 4);
        panel.add(comp, fg);
    }
}
