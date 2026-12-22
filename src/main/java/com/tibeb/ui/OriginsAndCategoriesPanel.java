package com.tibeb.ui;

import com.tibeb.domain.ArchivalStatus;
import com.tibeb.domain.CraftCategory;
import com.tibeb.domain.CraftOrigin;
import com.tibeb.service.CraftCategoryService;
import com.tibeb.service.CraftOriginService;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.List;
import java.util.function.Consumer;

/**
 * Functionalities #3 & #10: Craft Origins, Cultural Heritage Info, and Controlled Craft Categories.
 */
public class OriginsAndCategoriesPanel extends JPanel implements TibebView {

    private final CraftOriginService originService;
    private final CraftCategoryService categoryService;
    private final Consumer<String> statusSink;
    private final Runnable onAuthLost;

    final JTabbedPane tabs = new JTabbedPane();

    // Craft Origins components
    final DefaultTableModel originModel;
    final JTable originTable;
    final JTextField originNameField = new JTextField(20);
    final JTextField originRegionField = new JTextField(20);
    final JComboBox<ComboItem<CraftCategory>> originCategoryCombo = new JComboBox<>();
    final JTextArea originCulturalArea = new JTextArea(4, 22);
    final JTextArea originTechniqueArea = new JTextArea(4, 22);
    final JButton originCreateButton = TibebTheme.createPrimaryButton("Create Origin");
    final JButton originUpdateButton = TibebTheme.createGoldButton("Save Changes");
    final JButton originArchiveButton = TibebTheme.createSecondaryButton("Archive");
    final JButton originReactivateButton = TibebTheme.createSecondaryButton("Reactivate");
    final JButton originDeleteButton = TibebTheme.createDangerButton("Delete");
    final JButton originClearButton = TibebTheme.createSecondaryButton("Clear");

    // Craft Categories components
    final DefaultTableModel categoryModel;
    final JTable categoryTable;
    final JTextField categoryNameField = new JTextField(20);
    final JTextArea categoryDescArea = new JTextArea(4, 22);
    final JButton categoryAddButton = TibebTheme.createPrimaryButton("Add Category");
    final JButton categoryRenameButton = TibebTheme.createGoldButton("Rename / Update");
    final JButton categoryArchiveButton = TibebTheme.createSecondaryButton("Archive");
    final JButton categoryReactivateButton = TibebTheme.createSecondaryButton("Reactivate");
    final JButton categoryClearButton = TibebTheme.createSecondaryButton("Clear");

    private List<CraftOrigin> origins = List.of();
    private List<CraftCategory> categories = List.of();
    private CraftOrigin selectedOrigin;
    private CraftCategory selectedCategory;
    private boolean originMutationInFlight;
    private boolean categoryMutationInFlight;

    public OriginsAndCategoriesPanel(CraftOriginService originService,
                                     CraftCategoryService categoryService,
                                     Consumer<String> statusSink,
                                     Runnable onAuthLost) {
        this.originService = originService;
        this.categoryService = categoryService;
        this.statusSink = statusSink;
        this.onAuthLost = onAuthLost;

        setLayout(new BorderLayout(0, 10));
        setBackground(TibebTheme.IVORY);
        setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
        add(TibebTheme.createScreenTitle(
                "Craft Origins & Categories",
                "Functionalities #3 & #10 — Manage regional craft traditions and controlled craft category taxonomy"),
                BorderLayout.NORTH);

        // Tab 1: Craft Origins
        originModel = new DefaultTableModel(
                new String[]{"ID", "Origin Name", "Region", "Craft Category", "Status"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        originTable = new JTable(originModel);
        TibebTheme.styleTable(originTable);
        originTable.getColumnModel().getColumn(0).setMaxWidth(50);
        originTable.getColumnModel().getColumn(4).setCellRenderer(new TibebTheme.StatusBadgeRenderer());

        JPanel originListCard = TibebTheme.createCardPanel("Craft Origins");
        originListCard.add(TibebTheme.wrapScroll(originTable), BorderLayout.CENTER);

        JPanel originFormCard = TibebTheme.createCardPanel("Origin & Cultural Background");
        JPanel oForm = new JPanel(new GridBagLayout());
        oForm.setOpaque(false);
        originCulturalArea.setLineWrap(true);
        originCulturalArea.setWrapStyleWord(true);
        originTechniqueArea.setLineWrap(true);
        originTechniqueArea.setWrapStyleWord(true);
        addFormRow(oForm, 0, "Origin Name *:", originNameField);
        addFormRow(oForm, 1, "Region *:", originRegionField);
        addFormRow(oForm, 2, "Craft Category *:", originCategoryCombo);
        addFormRow(oForm, 3, "Cultural Background:", TibebTheme.wrapScroll(originCulturalArea));
        addFormRow(oForm, 4, "Traditional Techniques:", TibebTheme.wrapScroll(originTechniqueArea));
        originFormCard.add(oForm, BorderLayout.CENTER);

        JPanel oBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 4));
        oBtns.setOpaque(false);
        oBtns.add(originClearButton);
        oBtns.add(originDeleteButton);
        oBtns.add(originReactivateButton);
        oBtns.add(originArchiveButton);
        oBtns.add(originUpdateButton);
        oBtns.add(originCreateButton);
        originFormCard.add(oBtns, BorderLayout.SOUTH);

        JSplitPane originSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, originListCard, originFormCard);
        originSplit.setResizeWeight(0.52);
        originSplit.setBorder(null);
        originSplit.setOpaque(false);

        // Tab 2: Craft Categories
        categoryModel = new DefaultTableModel(
                new String[]{"ID", "Category Name", "System", "Status", "Description"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        categoryTable = new JTable(categoryModel);
        TibebTheme.styleTable(categoryTable);
        categoryTable.getColumnModel().getColumn(0).setMaxWidth(50);
        categoryTable.getColumnModel().getColumn(2).setMaxWidth(70);
        categoryTable.getColumnModel().getColumn(3).setCellRenderer(new TibebTheme.StatusBadgeRenderer());

        JPanel catListCard = TibebTheme.createCardPanel("Controlled Craft Categories");
        catListCard.add(TibebTheme.wrapScroll(categoryTable), BorderLayout.CENTER);

        JPanel catFormCard = TibebTheme.createCardPanel("Category Management");
        JPanel cForm = new JPanel(new GridBagLayout());
        cForm.setOpaque(false);
        categoryDescArea.setLineWrap(true);
        categoryDescArea.setWrapStyleWord(true);
        addFormRow(cForm, 0, "Category Name *:", categoryNameField);
        addFormRow(cForm, 1, "Description:", TibebTheme.wrapScroll(categoryDescArea));
        catFormCard.add(cForm, BorderLayout.CENTER);

        JPanel cBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 4));
        cBtns.setOpaque(false);
        cBtns.add(categoryClearButton);
        cBtns.add(categoryReactivateButton);
        cBtns.add(categoryArchiveButton);
        cBtns.add(categoryRenameButton);
        cBtns.add(categoryAddButton);
        catFormCard.add(cBtns, BorderLayout.SOUTH);

        JSplitPane catSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, catListCard, catFormCard);
        catSplit.setResizeWeight(0.56);
        catSplit.setBorder(null);
        catSplit.setOpaque(false);

        tabs.addTab("Craft Origins (#3)", originSplit);
        tabs.addTab("Craft Categories (#10)", catSplit);
        add(tabs, BorderLayout.CENTER);

        originTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                onOriginSelected();
            }
        });
        categoryTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                onCategorySelected();
            }
        });

        originClearButton.addActionListener(e -> clearOriginForm());
        originCreateButton.addActionListener(e -> createOrigin());
        originUpdateButton.addActionListener(e -> updateOrigin());
        originArchiveButton.addActionListener(e -> toggleOriginArchive(true));
        originReactivateButton.addActionListener(e -> toggleOriginArchive(false));
        originDeleteButton.addActionListener(e -> deleteOrigin());

        categoryClearButton.addActionListener(e -> clearCategoryForm());
        categoryAddButton.addActionListener(e -> addCategory());
        categoryRenameButton.addActionListener(e -> renameCategory());
        categoryArchiveButton.addActionListener(e -> toggleCategoryArchive(true));
        categoryReactivateButton.addActionListener(e -> toggleCategoryArchive(false));

        updateOriginButtons();
        updateCategoryButtons();
    }

    @Override
    public void refreshData() {
        AsyncTaskRunner.run(this, "Loading origins and categories",
                () -> new Snapshot(originService.findAll(), categoryService.findAll()),
                snap -> {
                    this.origins = snap.origins();
                    this.categories = snap.categories();
                    populateCategories();
                    populateOrigins();
                },
                statusSink,
                onAuthLost);
    }

    private void populateCategories() {
        categoryModel.setRowCount(0);
        Long prevCatId = selectedOriginCategoryId();
        originCategoryCombo.removeAllItems();

        for (CraftCategory c : categories) {
            categoryModel.addRow(new Object[]{
                    c.getId(), c.getName(), c.isSystemCategory() ? "Yes" : "No",
                    c.getStatus().name(), c.getDescription()
            });
            String label = c.getName() + (c.getStatus() == ArchivalStatus.ARCHIVED ? " [ARCHIVED]" : "");
            originCategoryCombo.addItem(new ComboItem<>(c.getId(), label, c));
        }

        if (prevCatId != null) {
            selectOriginCategoryById(prevCatId);
        }
        if (selectedCategory != null && selectedCategory.getId() != null) {
            for (int i = 0; i < categories.size(); i++) {
                if (selectedCategory.getId().equals(categories.get(i).getId())) {
                    categoryTable.setRowSelectionInterval(i, i);
                    break;
                }
            }
        }
    }

    private void populateOrigins() {
        originModel.setRowCount(0);
        for (CraftOrigin o : origins) {
            originModel.addRow(new Object[]{
                    o.getId(), o.getOriginName(), o.getRegion(), o.getCraftCategoryName(), o.getStatus().name()
            });
        }
        if (selectedOrigin != null && selectedOrigin.getId() != null) {
            for (int i = 0; i < origins.size(); i++) {
                if (selectedOrigin.getId().equals(origins.get(i).getId())) {
                    originTable.setRowSelectionInterval(i, i);
                    break;
                }
            }
        }
    }

    private void onOriginSelected() {
        int idx = originTable.getSelectedRow();
        if (idx < 0 || idx >= origins.size()) {
            selectedOrigin = null;
            updateOriginButtons();
            return;
        }
        CraftOrigin o = origins.get(idx);
        selectedOrigin = o;
        originNameField.setText(o.getOriginName());
        originRegionField.setText(o.getRegion());
        selectOriginCategoryById(o.getCraftCategoryId());
        originCulturalArea.setText(o.getCulturalBackground());
        originTechniqueArea.setText(o.getTraditionalTechniques());
        updateOriginButtons();
    }

    private void onCategorySelected() {
        int idx = categoryTable.getSelectedRow();
        if (idx < 0 || idx >= categories.size()) {
            selectedCategory = null;
            updateCategoryButtons();
            return;
        }
        CraftCategory c = categories.get(idx);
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
        originCreateButton.setEnabled(!originMutationInFlight);
        originUpdateButton.setEnabled(hasSel);
        originDeleteButton.setEnabled(hasSel);
        originArchiveButton.setEnabled(hasSel && selectedOrigin.getStatus() == ArchivalStatus.ACTIVE);
        originReactivateButton.setEnabled(hasSel && selectedOrigin.getStatus() == ArchivalStatus.ARCHIVED);
    }

    private void setCategoryMutationBusy(boolean busy) {
        this.categoryMutationInFlight = busy;
        updateCategoryButtons();
    }

    private void updateCategoryButtons() {
        boolean hasSel = !categoryMutationInFlight && selectedCategory != null && selectedCategory.getId() != null;
        categoryAddButton.setEnabled(!categoryMutationInFlight);
        categoryRenameButton.setEnabled(hasSel);
        categoryArchiveButton.setEnabled(hasSel && selectedCategory.getStatus() == ArchivalStatus.ACTIVE);
        categoryReactivateButton.setEnabled(hasSel && selectedCategory.getStatus() == ArchivalStatus.ARCHIVED);
    }

    void clearOriginForm() {
        originTable.clearSelection();
        selectedOrigin = null;
        originNameField.setText("");
        originRegionField.setText("");
        if (originCategoryCombo.getItemCount() > 0) {
            originCategoryCombo.setSelectedIndex(0);
        }
        originCulturalArea.setText("");
        originTechniqueArea.setText("");
        updateOriginButtons();
    }

    void clearCategoryForm() {
        categoryTable.clearSelection();
        selectedCategory = null;
        categoryNameField.setText("");
        categoryDescArea.setText("");
        updateCategoryButtons();
    }

    void createOrigin() {
        if (originMutationInFlight) {
            return;
        }
        CraftOrigin draft = buildOriginDraft(null, ArchivalStatus.ACTIVE);
        setOriginMutationBusy(true);
        AsyncTaskRunner.run(this, "Creating craft origin",
                () -> originService.createOrigin(draft),
                saved -> {
                    selectedOrigin = saved;
                    refreshData();
                },
                statusSink,
                onAuthLost,
                () -> setOriginMutationBusy(false));
    }

    void updateOrigin() {
        if (originMutationInFlight || selectedOrigin == null) {
            return;
        }
        CraftOrigin draft = buildOriginDraft(selectedOrigin.getId(), selectedOrigin.getStatus());
        setOriginMutationBusy(true);
        AsyncTaskRunner.run(this, "Updating craft origin",
                () -> originService.updateOrigin(draft),
                saved -> {
                    selectedOrigin = saved;
                    refreshData();
                },
                statusSink,
                onAuthLost,
                () -> setOriginMutationBusy(false));
    }

    void toggleOriginArchive(boolean archive) {
        if (originMutationInFlight || selectedOrigin == null) {
            return;
        }
        long id = selectedOrigin.getId();
        setOriginMutationBusy(true);
        AsyncTaskRunner.run(this, archive ? "Archiving craft origin" : "Reactivating craft origin",
                () -> archive ? originService.archiveOrigin(id) : originService.reactivateOrigin(id),
                saved -> {
                    selectedOrigin = saved;
                    refreshData();
                },
                statusSink,
                onAuthLost,
                () -> setOriginMutationBusy(false));
    }

    void deleteOrigin() {
        if (originMutationInFlight || selectedOrigin == null) {
            return;
        }
        long id = selectedOrigin.getId();
        int confirm = JOptionPane.showConfirmDialog(this,
                "Delete craft origin '" + selectedOrigin.getOriginName() + "'?",
                "Confirm Origin Deletion", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (confirm != JOptionPane.YES_OPTION || originMutationInFlight) {
            return;
        }
        setOriginMutationBusy(true);
        AsyncTaskRunner.run(this, "Deleting craft origin",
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

    void addCategory() {
        if (categoryMutationInFlight) {
            return;
        }
        String name = categoryNameField.getText();
        String desc = categoryDescArea.getText();
        setCategoryMutationBusy(true);
        AsyncTaskRunner.run(this, "Adding craft category",
                () -> categoryService.addCategory(name, desc),
                saved -> {
                    selectedCategory = saved;
                    refreshData();
                },
                statusSink,
                onAuthLost,
                () -> setCategoryMutationBusy(false));
    }

    void renameCategory() {
        if (categoryMutationInFlight || selectedCategory == null) {
            return;
        }
        long id = selectedCategory.getId();
        String name = categoryNameField.getText();
        String desc = categoryDescArea.getText();
        setCategoryMutationBusy(true);
        AsyncTaskRunner.run(this, "Updating craft category",
                () -> categoryService.renameCategory(id, name, desc),
                saved -> {
                    selectedCategory = saved;
                    refreshData();
                },
                statusSink,
                onAuthLost,
                () -> setCategoryMutationBusy(false));
    }

    void toggleCategoryArchive(boolean archive) {
        if (categoryMutationInFlight || selectedCategory == null) {
            return;
        }
        long id = selectedCategory.getId();
        setCategoryMutationBusy(true);
        AsyncTaskRunner.run(this, archive ? "Archiving craft category" : "Reactivating craft category",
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
        Long catId = selectedOriginCategoryId();
        return new CraftOrigin(
                id,
                originNameField.getText(),
                originRegionField.getText(),
                catId,
                "",
                originCulturalArea.getText(),
                originTechniqueArea.getText(),
                status,
                null,
                null);
    }

    private Long selectedOriginCategoryId() {
        Object sel = originCategoryCombo.getSelectedItem();
        if (sel instanceof ComboItem<?> ci) {
            return ci.id();
        }
        return null;
    }

    private void selectOriginCategoryById(Long id) {
        if (id == null) {
            return;
        }
        for (int i = 0; i < originCategoryCombo.getItemCount(); i++) {
            if (id.equals(originCategoryCombo.getItemAt(i).id())) {
                originCategoryCombo.setSelectedIndex(i);
                return;
            }
        }
    }

    private static void addFormRow(JPanel panel, int row, String labelText, java.awt.Component comp) {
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

    private record Snapshot(List<CraftOrigin> origins, List<CraftCategory> categories) {
    }
}
