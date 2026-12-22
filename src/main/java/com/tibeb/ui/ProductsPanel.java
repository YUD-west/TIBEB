package com.tibeb.ui;

import com.tibeb.domain.ArchivalStatus;
import com.tibeb.domain.Artisan;
import com.tibeb.domain.CraftOrigin;
import com.tibeb.domain.MoneySantim;
import com.tibeb.domain.Product;
import com.tibeb.domain.ProductStatus;
import com.tibeb.service.ArtisanService;
import com.tibeb.service.CraftOriginService;
import com.tibeb.service.ProductService;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Functionality #2: Administrator Product Registration, Option A Ownership & Lifecycle Management.
 */
public class ProductsPanel extends JPanel implements TibebView {

    private final ProductService productService;
    private final ArtisanService artisanService;
    private final CraftOriginService originService;
    private final Consumer<String> statusSink;
    private final Runnable onAuthLost;

    final DefaultTableModel tableModel;
    final JTable table;

    final JTextField skuField = new JTextField(16);
    final JButton suggestSkuButton = TibebTheme.createSecondaryButton("Suggest");
    final JTextField nameField = new JTextField(22);
    final JComboBox<ComboItem<Artisan>> artisanCombo = new JComboBox<>();
    final JComboBox<ComboItem<CraftOrigin>> originCombo = new JComboBox<>();
    final JTextField materialsField = new JTextField(22);
    final JTextField unitPriceField = new JTextField(14);
    final JComboBox<ProductStatus> statusCombo = new JComboBox<>(ProductStatus.values());
    final JTextArea descArea = new JTextArea(4, 22);
    final JLabel optionANote = new JLabel("<html><body style='width:320px'>Option A rule: Artisan assignment locks permanently once linked stories or sales exist; unrelated fields remain editable even if referenced artisan/origin/category is later archived.</body></html>");

    final JButton registerButton = TibebTheme.createPrimaryButton("Register Product");
    final JButton updateButton = TibebTheme.createGoldButton("Save Changes");
    final JButton applyStatusButton = TibebTheme.createSecondaryButton("Update Status Only");
    final JButton deleteButton = TibebTheme.createDangerButton("Delete");
    final JButton clearButton = TibebTheme.createSecondaryButton("Clear");

    private List<Product> products = List.of();
    private Map<Long, Artisan> artisanMap = Map.of();
    private Map<Long, CraftOrigin> originMap = Map.of();
    private Product selectedProduct;
    private boolean mutationInFlight;

    public ProductsPanel(ProductService productService,
                         ArtisanService artisanService,
                         CraftOriginService originService,
                         Consumer<String> statusSink,
                         Runnable onAuthLost) {
        this.productService = productService;
        this.artisanService = artisanService;
        this.originService = originService;
        this.statusSink = statusSink;
        this.onAuthLost = onAuthLost;

        setLayout(new BorderLayout(0, 10));
        setBackground(TibebTheme.IVORY);
        setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
        add(TibebTheme.createScreenTitle(
                "Product Registry",
                "Functionality #2 — Register handmade products, pricing (exact ETB), Option A ownership, and lifecycle statuses"),
                BorderLayout.NORTH);

        tableModel = new DefaultTableModel(
                new String[]{"ID", "SKU", "Product Name", "Artisan", "Origin", "Materials", "Unit Price", "Status"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        table = new JTable(tableModel);
        TibebTheme.styleTable(table);
        table.getColumnModel().getColumn(0).setMaxWidth(50);
        table.getColumnModel().getColumn(7).setCellRenderer(new TibebTheme.StatusBadgeRenderer());

        JPanel listCard = TibebTheme.createCardPanel("Registered Products");
        listCard.add(TibebTheme.wrapScroll(table), BorderLayout.CENTER);

        JPanel formCard = TibebTheme.createCardPanel("Product Form");
        optionANote.setFont(TibebTheme.FONT_SMALL);
        optionANote.setForeground(TibebTheme.MUTED_SLATE);
        formCard.add(optionANote, BorderLayout.NORTH);

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        JPanel skuRow = new JPanel(new BorderLayout(6, 0));
        skuRow.setOpaque(false);
        skuRow.add(skuField, BorderLayout.CENTER);
        skuRow.add(suggestSkuButton, BorderLayout.EAST);

        descArea.setLineWrap(true);
        descArea.setWrapStyleWord(true);
        int r = 0;
        addRow(form, r++, "Product SKU:", skuRow);
        addRow(form, r++, "Product Name *:", nameField);
        addRow(form, r++, "Artisan *:", artisanCombo);
        addRow(form, r++, "Craft Origin *:", originCombo);
        addRow(form, r++, "Materials *:", materialsField);
        addRow(form, r++, "Unit Price (ETB) *:", unitPriceField);
        addRow(form, r++, "Status:", statusCombo);
        addRow(form, r, "Description:", TibebTheme.wrapScroll(descArea));
        formCard.add(form, BorderLayout.CENTER);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 4));
        btns.setOpaque(false);
        btns.add(clearButton);
        btns.add(deleteButton);
        btns.add(applyStatusButton);
        btns.add(updateButton);
        btns.add(registerButton);
        formCard.add(btns, BorderLayout.SOUTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, listCard, formCard);
        split.setResizeWeight(0.54);
        split.setBorder(null);
        split.setOpaque(false);
        add(split, BorderLayout.CENTER);

        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                onRowSelected();
            }
        });
        suggestSkuButton.addActionListener(e -> suggestSku());
        clearButton.addActionListener(e -> clearForm());
        registerButton.addActionListener(e -> registerProduct());
        updateButton.addActionListener(e -> updateProduct());
        applyStatusButton.addActionListener(e -> applyStatusOnly());
        deleteButton.addActionListener(e -> deleteProduct());

        updateButtonStates();
    }

    @Override
    public void refreshData() {
        AsyncTaskRunner.run(this, "Loading products",
                () -> new Snapshot(productService.findAll(), artisanService.findAll(), originService.findAll()),
                snap -> {
                    this.products = snap.products();
                    Map<Long, Artisan> am = new HashMap<>();
                    artisanCombo.removeAllItems();
                    for (Artisan a : snap.artisans()) {
                        am.put(a.getId(), a);
                        String label = a.getFullName() + " (" + a.getArtisanCode() + ")"
                                + (a.getStatus() == ArchivalStatus.ARCHIVED ? " [ARCHIVED]" : "");
                        artisanCombo.addItem(new ComboItem<>(a.getId(), label, a));
                    }
                    this.artisanMap = am;

                    Map<Long, CraftOrigin> om = new HashMap<>();
                    originCombo.removeAllItems();
                    for (CraftOrigin o : snap.origins()) {
                        om.put(o.getId(), o);
                        String label = o.getOriginName() + " (" + o.getRegion() + ")"
                                + (o.getStatus() == ArchivalStatus.ARCHIVED ? " [ARCHIVED]" : "");
                        originCombo.addItem(new ComboItem<>(o.getId(), label, o));
                    }
                    this.originMap = om;

                    tableModel.setRowCount(0);
                    for (Product p : this.products) {
                        Artisan a = artisanMap.get(p.getArtisanId());
                        CraftOrigin o = originMap.get(p.getOriginId());
                        tableModel.addRow(new Object[]{
                                p.getId(),
                                p.getProductSku(),
                                p.getName(),
                                a != null ? a.getFullName() : "#" + p.getArtisanId(),
                                o != null ? o.getOriginName() : "#" + p.getOriginId(),
                                p.getMaterials(),
                                p.getUnitPrice().toEtbFormatted(),
                                p.getStatus().name()
                        });
                    }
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
        for (int i = 0; i < products.size(); i++) {
            if (id.equals(products.get(i).getId())) {
                table.setRowSelectionInterval(i, i);
                onRowSelected();
                return;
            }
        }
        clearForm();
    }

    private void onRowSelected() {
        int idx = table.getSelectedRow();
        if (idx < 0 || idx >= products.size()) {
            selectedProduct = null;
            updateButtonStates();
            return;
        }
        Product p = products.get(idx);
        selectedProduct = p;
        skuField.setText(p.getProductSku());
        nameField.setText(p.getName());
        selectCombo(artisanCombo, p.getArtisanId());
        selectCombo(originCombo, p.getOriginId());
        materialsField.setText(p.getMaterials());
        unitPriceField.setText(p.getUnitPrice().toEtbPlainString());
        statusCombo.setSelectedItem(p.getStatus());
        descArea.setText(p.getDescription());
        updateButtonStates();
    }

    private void setMutationBusy(boolean busy) {
        this.mutationInFlight = busy;
        updateButtonStates();
    }

    private void updateButtonStates() {
        boolean hasSel = !mutationInFlight && selectedProduct != null && selectedProduct.getId() != null;
        registerButton.setEnabled(!mutationInFlight);
        updateButton.setEnabled(hasSel);
        applyStatusButton.setEnabled(hasSel);
        deleteButton.setEnabled(hasSel);
    }

    void clearForm() {
        table.clearSelection();
        selectedProduct = null;
        skuField.setText("");
        nameField.setText("");
        if (artisanCombo.getItemCount() > 0) {
            artisanCombo.setSelectedIndex(0);
        }
        if (originCombo.getItemCount() > 0) {
            originCombo.setSelectedIndex(0);
        }
        materialsField.setText("");
        unitPriceField.setText("");
        statusCombo.setSelectedItem(ProductStatus.ACTIVE);
        descArea.setText("");
        updateButtonStates();
    }

    private void suggestSku() {
        AsyncTaskRunner.run(this, "Suggesting product SKU",
                productService::suggestNextProductSku,
                skuField::setText,
                statusSink,
                onAuthLost);
    }

    void registerProduct() {
        if (mutationInFlight) {
            return;
        }
        Product draft = captureDraftOnEdt(null, "Registering product");
        if (draft == null) {
            return;
        }
        setMutationBusy(true);
        AsyncTaskRunner.run(this, "Registering product",
                () -> productService.registerProduct(draft),
                saved -> {
                    selectedProduct = saved;
                    refreshData();
                },
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    void updateProduct() {
        if (mutationInFlight || selectedProduct == null) {
            return;
        }
        long id = selectedProduct.getId();
        Product draft = captureDraftOnEdt(id, "Updating product");
        if (draft == null) {
            return;
        }
        setMutationBusy(true);
        AsyncTaskRunner.run(this, "Updating product",
                () -> productService.updateProduct(draft),
                saved -> {
                    selectedProduct = saved;
                    refreshData();
                },
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    private Product captureDraftOnEdt(Long id, String actionLabel) {
        try {
            return buildDraft(id);
        } catch (RuntimeException ex) {
            if (statusSink != null) {
                statusSink.accept("Attention needed: " + actionLabel);
            }
            UiErrorHandler.handle(this, actionLabel, ex, onAuthLost);
            return null;
        }
    }

    void applyStatusOnly() {
        if (mutationInFlight || selectedProduct == null) {
            return;
        }
        long id = selectedProduct.getId();
        ProductStatus next = (ProductStatus) statusCombo.getSelectedItem();
        setMutationBusy(true);
        AsyncTaskRunner.run(this, "Updating product status",
                () -> productService.updateProductStatus(id, next),
                saved -> {
                    selectedProduct = saved;
                    refreshData();
                },
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    void deleteProduct() {
        if (mutationInFlight || selectedProduct == null) {
            return;
        }
        long id = selectedProduct.getId();
        int confirm = JOptionPane.showConfirmDialog(this,
                "Delete product '" + selectedProduct.getName() + "' (" + selectedProduct.getProductSku() + ")?\n"
                        + "(Blocked automatically if a digital identity or sales record exists.)",
                "Confirm Product Deletion", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (confirm != JOptionPane.YES_OPTION || mutationInFlight) {
            return;
        }
        setMutationBusy(true);
        AsyncTaskRunner.run(this, "Deleting product",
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

    private Product buildDraft(Long id) {
        MoneySantim price = MoneySantim.parseBoundedUnitPriceEtb(unitPriceField.getText());
        Long artId = selectedId(artisanCombo);
        Long origId = selectedId(originCombo);
        ProductStatus st = (ProductStatus) statusCombo.getSelectedItem();
        return new Product(
                id,
                skuField.getText(),
                nameField.getText(),
                artId,
                origId,
                materialsField.getText(),
                descArea.getText(),
                price,
                st,
                null,
                null);
    }

    private static <T> Long selectedId(JComboBox<ComboItem<T>> combo) {
        Object sel = combo.getSelectedItem();
        return sel instanceof ComboItem<?> ci ? ci.id() : null;
    }

    private static <T> void selectCombo(JComboBox<ComboItem<T>> combo, Long id) {
        if (id == null) {
            return;
        }
        for (int i = 0; i < combo.getItemCount(); i++) {
            if (id.equals(combo.getItemAt(i).id())) {
                combo.setSelectedIndex(i);
                return;
            }
        }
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

    private record Snapshot(List<Product> products, List<Artisan> artisans, List<CraftOrigin> origins) {
    }
}
