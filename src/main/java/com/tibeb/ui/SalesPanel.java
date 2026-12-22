package com.tibeb.ui;

import com.tibeb.domain.DistributionChannel;
import com.tibeb.domain.MoneySantim;
import com.tibeb.domain.Product;
import com.tibeb.domain.ProductStatus;
import com.tibeb.domain.SaleLedgerView;
import com.tibeb.domain.SaleRecord;
import com.tibeb.domain.SaleRecordStatus;
import com.tibeb.service.ProductService;
import com.tibeb.service.SalesService;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;

/**
 * Functionality #9: Administrator Append-Only Sales & Product Distribution Records.
 */
public class SalesPanel extends JPanel implements TibebView {

    private final SalesService salesService;
    private final ProductService productService;
    private final Consumer<String> statusSink;
    private final Runnable onAuthLost;

    final JComboBox<String> ledgerFilterCombo = new JComboBox<>(new String[]{"ALL", "RECORDED", "VOIDED"});
    final DefaultTableModel ledgerModel;
    final JTable ledgerTable;
    final JButton voidSaleButton = TibebTheme.createDangerButton("Void Selected Sale...");

    final JComboBox<ComboItem<Product>> productCombo = new JComboBox<>();
    final JTextField saleRefField = new JTextField(16);
    final JButton suggestRefButton = TibebTheme.createSecondaryButton("Suggest");
    final JSpinner quantitySpinner = new JSpinner(new SpinnerNumberModel(1, 1, MoneySantim.MAX_SALE_QUANTITY, 1));
    final JTextField unitPriceField = new JTextField(12);
    final JLabel totalPreviewLabel = new JLabel("0.00 ETB");
    final JTextField artisanEarningField = new JTextField(12);
    final JComboBox<DistributionChannel> channelCombo = new JComboBox<>(DistributionChannel.values());
    final JTextField destinationField = new JTextField(20);
    final JTextField saleDateField = new JTextField(LocalDate.now().toString(), 12);
    final JTextArea notesArea = new JTextArea(3, 20);
    final JButton recordSaleButton = TibebTheme.createPrimaryButton("Record Sale");
    final JButton clearButton = TibebTheme.createSecondaryButton("Clear");

    private List<SaleLedgerView> ledgerRows = List.of();
    private boolean autoPopulatePrice = true;
    private boolean mutationInFlight;

    public SalesPanel(SalesService salesService,
                      ProductService productService,
                      Consumer<String> statusSink,
                      Runnable onAuthLost) {
        this.salesService = salesService;
        this.productService = productService;
        this.statusSink = statusSink;
        this.onAuthLost = onAuthLost;

        setLayout(new BorderLayout(0, 10));
        setBackground(TibebTheme.IVORY);
        setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.add(TibebTheme.createScreenTitle(
                "Sales & Product Records",
                "Functionality #9 — Record ACTIVE product sales (santim precision) and manage append-only voided audit records"),
                BorderLayout.WEST);
        JPanel filterBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        filterBar.setOpaque(false);
        filterBar.add(new JLabel("Ledger Filter:"));
        filterBar.add(ledgerFilterCombo);
        top.add(filterBar, BorderLayout.EAST);
        add(top, BorderLayout.NORTH);

        ledgerModel = new DefaultTableModel(
                new String[]{"ID", "Reference", "Date", "SKU", "Product", "Artisan", "Qty",
                        "Unit Price", "Total", "Earning", "Channel", "Status", "Void Reason"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        ledgerTable = new JTable(ledgerModel);
        TibebTheme.styleTable(ledgerTable);
        ledgerTable.getColumnModel().getColumn(0).setMaxWidth(48);
        ledgerTable.getColumnModel().getColumn(6).setMaxWidth(55);
        ledgerTable.getColumnModel().getColumn(11).setCellRenderer(new TibebTheme.StatusBadgeRenderer());

        JPanel ledgerCard = TibebTheme.createCardPanel("Append-Only Sales Ledger");
        ledgerCard.add(TibebTheme.wrapScroll(ledgerTable), BorderLayout.CENTER);
        JPanel ledgerFooter = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 4));
        ledgerFooter.setOpaque(false);
        voidSaleButton.setEnabled(false);
        ledgerFooter.add(voidSaleButton);
        ledgerCard.add(ledgerFooter, BorderLayout.SOUTH);

        JPanel formCard = TibebTheme.createCardPanel("Record Sale (ACTIVE Products Only)");
        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);

        JPanel refRow = new JPanel(new BorderLayout(6, 0));
        refRow.setOpaque(false);
        refRow.add(saleRefField, BorderLayout.CENTER);
        refRow.add(suggestRefButton, BorderLayout.EAST);

        totalPreviewLabel.setFont(TibebTheme.FONT_BOLD);
        totalPreviewLabel.setForeground(TibebTheme.FOREST_GREEN);
        notesArea.setLineWrap(true);
        notesArea.setWrapStyleWord(true);

        int r = 0;
        addRow(form, r++, "Product *:", productCombo);
        addRow(form, r++, "Sale Reference:", refRow);
        addRow(form, r++, "Quantity *:", quantitySpinner);
        addRow(form, r++, "Unit Price (ETB) *:", unitPriceField);
        addRow(form, r++, "Calculated Total:", totalPreviewLabel);
        addRow(form, r++, "Artisan Earning (ETB) *:", artisanEarningField);
        addRow(form, r++, "Channel *:", channelCombo);
        addRow(form, r++, "Destination Info:", destinationField);
        addRow(form, r++, "Sale Date (YYYY-MM-DD) *:", saleDateField);
        addRow(form, r, "Notes:", TibebTheme.wrapScroll(notesArea));
        formCard.add(form, BorderLayout.CENTER);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 4));
        btns.setOpaque(false);
        btns.add(clearButton);
        btns.add(recordSaleButton);
        formCard.add(btns, BorderLayout.SOUTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, ledgerCard, formCard);
        split.setResizeWeight(0.60);
        split.setBorder(null);
        split.setOpaque(false);
        add(split, BorderLayout.CENTER);

        ledgerFilterCombo.addActionListener(e -> loadLedger());
        ledgerTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                updateVoidButton();
            }
        });
        productCombo.addActionListener(e -> {
            if (autoPopulatePrice && productCombo.getSelectedItem() instanceof ComboItem<?> ci
                    && ci.value() instanceof Product p) {
                unitPriceField.setText(p.getUnitPrice().toEtbPlainString());
                updateTotalPreview();
            }
        });
        quantitySpinner.addChangeListener(e -> updateTotalPreview());
        unitPriceField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { updateTotalPreview(); }
            @Override public void removeUpdate(DocumentEvent e) { updateTotalPreview(); }
            @Override public void changedUpdate(DocumentEvent e) { updateTotalPreview(); }
        });

        suggestRefButton.addActionListener(e -> suggestReference());
        clearButton.addActionListener(e -> clearForm());
        recordSaleButton.addActionListener(e -> recordSale());
        voidSaleButton.addActionListener(e -> voidSelectedSale());
    }

    @Override
    public void refreshData() {
        SaleRecordStatus stFilter = resolveStatusFilter();
        AsyncTaskRunner.run(this, "Loading products & sales ledger",
                () -> new Snapshot(
                        productService.findAll().stream()
                                .filter(p -> p.getStatus() == ProductStatus.ACTIVE)
                                .toList(),
                        salesService.findLedgerViews(stFilter)),
                snap -> {
                    autoPopulatePrice = false;
                    Long prevProdId = selectedProductId();
                    productCombo.removeAllItems();
                    for (Product p : snap.activeProducts()) {
                        productCombo.addItem(new ComboItem<>(
                                p.getId(),
                                p.getName() + " (" + p.getProductSku() + " — " + p.getUnitPrice().toEtbFormatted() + ")",
                                p));
                    }
                    if (prevProdId != null) {
                        selectProductById(prevProdId);
                    }
                    autoPopulatePrice = true;
                    if (unitPriceField.getText().isBlank() && productCombo.getSelectedItem() instanceof ComboItem<?> ci
                            && ci.value() instanceof Product p) {
                        unitPriceField.setText(p.getUnitPrice().toEtbPlainString());
                    }
                    applyLedgerRows(snap.ledger());
                    updateTotalPreview();
                },
                statusSink,
                onAuthLost);
    }

    private void loadLedger() {
        SaleRecordStatus stFilter = resolveStatusFilter();
        AsyncTaskRunner.run(this, "Loading sales ledger",
                () -> salesService.findLedgerViews(stFilter),
                this::applyLedgerRows,
                statusSink,
                onAuthLost);
    }

    private void applyLedgerRows(List<SaleLedgerView> rows) {
        this.ledgerRows = rows == null ? List.of() : List.copyOf(rows);
        ledgerModel.setRowCount(0);
        for (SaleLedgerView v : this.ledgerRows) {
            String statusDisplay = v.recordStatus() == SaleRecordStatus.VOIDED ? "[VOIDED]" : v.recordStatus().name();
            ledgerModel.addRow(new Object[]{
                    v.id(),
                    v.saleReference(),
                    v.saleDate().toString(),
                    v.productSku(),
                    v.productName(),
                    v.artisanName(),
                    v.quantity(),
                    v.unitPrice().toEtbFormatted(),
                    v.totalAmount().toEtbFormatted(),
                    v.artisanEarning().toEtbFormatted(),
                    v.distributionChannel().name(),
                    statusDisplay,
                    v.voidReason() == null ? "" : v.voidReason()
            });
        }
        updateVoidButton();
    }

    private void setMutationBusy(boolean busy) {
        this.mutationInFlight = busy;
        recordSaleButton.setEnabled(!busy);
        updateVoidButton();
    }

    private void updateVoidButton() {
        int idx = ledgerTable.getSelectedRow();
        boolean valid = !mutationInFlight && idx >= 0 && idx < ledgerRows.size()
                && ledgerRows.get(idx).recordStatus() == SaleRecordStatus.RECORDED;
        voidSaleButton.setEnabled(valid);
    }

    private void updateTotalPreview() {
        try {
            int qty = ((Number) quantitySpinner.getValue()).intValue();
            MoneySantim unit = MoneySantim.parseBoundedUnitPriceEtb(unitPriceField.getText());
            totalPreviewLabel.setText(unit.multiplyQuantity(qty).toEtbFormatted());
        } catch (RuntimeException ex) {
            totalPreviewLabel.setText("—");
        }
    }

    private void suggestReference() {
        AsyncTaskRunner.run(this, "Suggesting sale reference",
                salesService::suggestNextSaleReference,
                saleRefField::setText,
                statusSink,
                onAuthLost);
    }

    void clearForm() {
        saleRefField.setText("");
        quantitySpinner.setValue(1);
        artisanEarningField.setText("");
        destinationField.setText("");
        saleDateField.setText(LocalDate.now().toString());
        notesArea.setText("");
        if (productCombo.getSelectedItem() instanceof ComboItem<?> ci && ci.value() instanceof Product p) {
            unitPriceField.setText(p.getUnitPrice().toEtbPlainString());
        } else {
            unitPriceField.setText("");
        }
        updateTotalPreview();
    }

    void recordSale() {
        if (mutationInFlight) {
            return;
        }
        SaleRecord draft = captureSaleDraftOnEdt("Recording sale");
        if (draft == null) {
            return;
        }
        setMutationBusy(true);
        AsyncTaskRunner.run(this, "Recording sale",
                () -> salesService.recordSale(draft),
                saved -> {
                    clearForm();
                    refreshData();
                },
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    private SaleRecord captureSaleDraftOnEdt(String actionLabel) {
        try {
            Long productId = selectedProductId();
            int qty = ((Number) quantitySpinner.getValue()).intValue();
            MoneySantim unitPrice = MoneySantim.parseBoundedUnitPriceEtb(unitPriceField.getText());
            MoneySantim total = unitPrice.multiplyQuantity(qty);
            MoneySantim earning = MoneySantim.parseEtb(artisanEarningField.getText());
            LocalDate saleDate = TibebTheme.parseIsoDate(saleDateField.getText(), "Sale date");
            return new SaleRecord(
                    null,
                    saleRefField.getText(),
                    productId,
                    qty,
                    unitPrice,
                    total,
                    earning,
                    (DistributionChannel) channelCombo.getSelectedItem(),
                    destinationField.getText(),
                    saleDate,
                    notesArea.getText(),
                    SaleRecordStatus.RECORDED,
                    "",
                    null,
                    null,
                    null);
        } catch (RuntimeException ex) {
            if (statusSink != null) {
                statusSink.accept("Attention needed: " + actionLabel);
            }
            UiErrorHandler.handle(this, actionLabel, ex, onAuthLost);
            return null;
        }
    }

    void voidSelectedSale() {
        if (mutationInFlight) {
            return;
        }
        int idx = ledgerTable.getSelectedRow();
        if (idx < 0 || idx >= ledgerRows.size()) {
            return;
        }
        SaleLedgerView target = ledgerRows.get(idx);
        String reason = JOptionPane.showInputDialog(this,
                "Enter mandatory void reason for sale " + target.saleReference() + ":",
                "Void Sale Record", JOptionPane.WARNING_MESSAGE);
        if (reason == null) {
            return;
        }
        voidSaleWithReason(target.id(), reason);
    }

    public void voidSaleWithReason(long saleId, String reason) {
        if (mutationInFlight) {
            return;
        }
        setMutationBusy(true);
        AsyncTaskRunner.run(this, "Voiding sale record",
                () -> {
                    salesService.voidSale(saleId, reason);
                    return Boolean.TRUE;
                },
                ok -> refreshData(),
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    private SaleRecordStatus resolveStatusFilter() {
        String sel = (String) ledgerFilterCombo.getSelectedItem();
        if ("RECORDED".equals(sel)) {
            return SaleRecordStatus.RECORDED;
        }
        if ("VOIDED".equals(sel)) {
            return SaleRecordStatus.VOIDED;
        }
        return null;
    }

    private Long selectedProductId() {
        Object sel = productCombo.getSelectedItem();
        return sel instanceof ComboItem<?> ci ? ci.id() : null;
    }

    private void selectProductById(Long id) {
        for (int i = 0; i < productCombo.getItemCount(); i++) {
            if (id.equals(productCombo.getItemAt(i).id())) {
                productCombo.setSelectedIndex(i);
                return;
            }
        }
    }

    private static void addRow(JPanel panel, int row, String labelText, java.awt.Component comp) {
        GridBagConstraints lg = new GridBagConstraints();
        lg.gridx = 0;
        lg.gridy = row;
        lg.anchor = GridBagConstraints.NORTHWEST;
        lg.insets = new Insets(4, 4, 4, 10);
        JLabel l = new JLabel(labelText);
        l.setFont(TibebTheme.FONT_BOLD);
        panel.add(l, lg);

        GridBagConstraints fg = new GridBagConstraints();
        fg.gridx = 1;
        fg.gridy = row;
        fg.weightx = 1.0;
        fg.fill = comp instanceof javax.swing.JScrollPane ? GridBagConstraints.BOTH : GridBagConstraints.HORIZONTAL;
        fg.insets = new Insets(4, 0, 4, 4);
        panel.add(comp, fg);
    }

    private record Snapshot(List<Product> activeProducts, List<SaleLedgerView> ledger) {
    }
}
