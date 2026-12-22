package com.tibeb.ui;

import com.tibeb.domain.DigitalIdentity;
import com.tibeb.domain.IdentityStatus;
import com.tibeb.domain.Product;
import com.tibeb.service.DigitalIdentityService;
import com.tibeb.service.ProductService;
import com.tibeb.service.QrCodeService;

import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Functionalities #5 & #6: Digital Product Identity Lifecycle & Offline Self-Contained QR Generation.
 */
public class DigitalIdentityQrPanel extends JPanel implements TibebView {

    private final DigitalIdentityService identityService;
    private final QrCodeService qrCodeService;
    private final ProductService productService;
    private final Consumer<String> statusSink;
    private final Runnable onAuthLost;

    final DefaultTableModel tableModel;
    final JTable table;

    final JButton issueButton = TibebTheme.createPrimaryButton("Issue Passport (#5)");
    final JButton refreshSnapshotButton = TibebTheme.createGoldButton("Refresh Snapshot");
    final JButton revokeButton = TibebTheme.createDangerButton("Revoke");
    final JButton reactivateButton = TibebTheme.createSecondaryButton("Reactivate");
    final JButton exportPngButton = TibebTheme.createPrimaryButton("Export QR PNG (#6)...");

    final JLabel qrImageLabel = new JLabel("Select a product to view QR identity status", SwingConstants.CENTER);
    final JLabel identitySummaryLabel = new JLabel("No product selected");
    final JTextArea payloadArea = new JTextArea(11, 34);

    private List<ProductIdentityRow> rows = List.of();
    private ProductIdentityRow selectedRow;
    private boolean mutationInFlight;
    private boolean exportInFlight;

    public DigitalIdentityQrPanel(DigitalIdentityService identityService,
                                  QrCodeService qrCodeService,
                                  ProductService productService,
                                  Consumer<String> statusSink,
                                  Runnable onAuthLost) {
        this.identityService = identityService;
        this.qrCodeService = qrCodeService;
        this.productService = productService;
        this.statusSink = statusSink;
        this.onAuthLost = onAuthLost;

        setLayout(new BorderLayout(0, 10));
        setBackground(TibebTheme.IVORY);
        setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
        add(TibebTheme.createScreenTitle(
                "Digital Identity & QR Codes",
                "Functionalities #5 & #6 — Issue offline craft passports, inspect canonical payloads, refresh stale snapshots, and export QR PNGs"),
                BorderLayout.NORTH);

        tableModel = new DefaultTableModel(
                new String[]{"Product ID", "SKU", "Product Name", "Product Status", "Passport Code", "Identity Status", "Snapshot"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        table = new JTable(tableModel);
        TibebTheme.styleTable(table);
        table.getColumnModel().getColumn(0).setMaxWidth(68);
        table.getColumnModel().getColumn(3).setCellRenderer(new TibebTheme.StatusBadgeRenderer());
        table.getColumnModel().getColumn(5).setCellRenderer(new TibebTheme.StatusBadgeRenderer());
        table.getColumnModel().getColumn(6).setCellRenderer(new TibebTheme.StatusBadgeRenderer());

        JPanel listCard = TibebTheme.createCardPanel("Product Digital Passports");
        listCard.add(TibebTheme.wrapScroll(table), BorderLayout.CENTER);

        JPanel rightCard = TibebTheme.createCardPanel("Live QR Preview & Canonical 9-Line Payload");
        identitySummaryLabel.setFont(TibebTheme.FONT_BOLD);
        identitySummaryLabel.setForeground(TibebTheme.FOREST_GREEN);
        rightCard.add(identitySummaryLabel, BorderLayout.NORTH);

        JPanel previewCenter = new JPanel(new BorderLayout(0, 10));
        previewCenter.setOpaque(false);
        qrImageLabel.setPreferredSize(new Dimension(290, 290));
        qrImageLabel.setBorder(BorderFactory.createLineBorder(TibebTheme.BORDER_SAND, 1));
        qrImageLabel.setOpaque(true);
        qrImageLabel.setBackground(TibebTheme.CARD_WHITE);
        previewCenter.add(qrImageLabel, BorderLayout.NORTH);

        payloadArea.setEditable(false);
        payloadArea.setFont(TibebTheme.FONT_MONO);
        payloadArea.setLineWrap(false);
        previewCenter.add(TibebTheme.wrapScroll(payloadArea), BorderLayout.CENTER);
        rightCard.add(previewCenter, BorderLayout.CENTER);

        JPanel btnBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 4));
        btnBar.setOpaque(false);
        btnBar.add(issueButton);
        btnBar.add(refreshSnapshotButton);
        btnBar.add(revokeButton);
        btnBar.add(reactivateButton);
        btnBar.add(exportPngButton);
        rightCard.add(btnBar, BorderLayout.SOUTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, listCard, rightCard);
        split.setResizeWeight(0.55);
        split.setBorder(null);
        split.setOpaque(false);
        add(split, BorderLayout.CENTER);

        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                onRowSelected();
            }
        });
        issueButton.addActionListener(e -> issuePassport());
        refreshSnapshotButton.addActionListener(e -> refreshSnapshot());
        revokeButton.addActionListener(e -> revokePassport());
        reactivateButton.addActionListener(e -> reactivatePassport());
        exportPngButton.addActionListener(e -> exportPng());

        updateButtonStates();
    }

    @Override
    public void refreshData() {
        Long prevProdId = selectedRow != null ? selectedRow.product().getId() : null;
        AsyncTaskRunner.run(this, "Loading digital identities",
                () -> {
                    List<Product> products = productService.findAll();
                    List<ProductIdentityRow> out = new ArrayList<>(products.size());
                    for (Product p : products) {
                        Optional<DigitalIdentity> idOpt = identityService.findByProductId(p.getId());
                        boolean stale = idOpt.isPresent() && identityService.isSnapshotStale(p.getId());
                        out.add(new ProductIdentityRow(p, idOpt.orElse(null), stale));
                    }
                    return out;
                },
                list -> {
                    this.rows = list == null ? List.of() : List.copyOf(list);
                    tableModel.setRowCount(0);
                    for (ProductIdentityRow r : this.rows) {
                        DigitalIdentity di = r.identity();
                        tableModel.addRow(new Object[]{
                                r.product().getId(),
                                r.product().getProductSku(),
                                r.product().getName(),
                                r.product().getStatus().name(),
                                di != null ? di.getPassportCode() : "Not Issued",
                                di != null ? di.getStatus().name() : "NONE",
                                di == null ? "NONE" : (r.stale() ? "STALE" : "CURRENT")
                        });
                    }
                    if (prevProdId != null) {
                        for (int i = 0; i < rows.size(); i++) {
                            if (prevProdId.equals(rows.get(i).product().getId())) {
                                table.setRowSelectionInterval(i, i);
                                return;
                            }
                        }
                    }
                    onRowSelected();
                },
                statusSink,
                onAuthLost);
    }

    private void onRowSelected() {
        int idx = table.getSelectedRow();
        if (idx < 0 || idx >= rows.size()) {
            selectedRow = null;
            identitySummaryLabel.setText("No product selected");
            qrImageLabel.setIcon(null);
            qrImageLabel.setText("Select a product to view QR identity status");
            payloadArea.setText("");
            updateButtonStates();
            return;
        }
        selectedRow = rows.get(idx);
        Product p = selectedRow.product();
        DigitalIdentity di = selectedRow.identity();
        if (di == null) {
            identitySummaryLabel.setText(p.getName() + " (" + p.getProductSku() + ") — Passport not yet issued");
            qrImageLabel.setIcon(null);
            qrImageLabel.setText("Passport not issued (" + p.getStatus().name() + ")");
            payloadArea.setText("");
            updateButtonStates();
            return;
        }

        identitySummaryLabel.setText(di.getPassportCode()
                + " [" + di.getStatus().name() + "] — "
                + (selectedRow.stale() ? "SNAPSHOT STALE (refresh recommended)" : "Snapshot Current")
                + " | SHA-256: " + di.getPayloadChecksum().substring(0, 16) + "...");
        payloadArea.setText(di.getQrPayload());
        payloadArea.setCaretPosition(0);

        if (di.getStatus() == IdentityStatus.REVOKED) {
            qrImageLabel.setIcon(null);
            qrImageLabel.setText("QR Preview Blocked — Passport is REVOKED");
            updateButtonStates();
            return;
        }

        long productId = p.getId();
        AsyncTaskRunner.run(this, "Rendering QR preview",
                () -> qrCodeService.renderQrImage(productId, 270),
                img -> {
                    if (selectedRow != null && productId == selectedRow.product().getId()) {
                        qrImageLabel.setText("");
                        qrImageLabel.setIcon(new ImageIcon(img));
                    }
                },
                statusSink,
                onAuthLost);
        updateButtonStates();
    }

    private void setMutationBusy(boolean busy) {
        this.mutationInFlight = busy;
        updateButtonStates();
    }

    private void setExportBusy(boolean busy) {
        this.exportInFlight = busy;
        updateButtonStates();
    }

    private void updateButtonStates() {
        boolean activeGuard = !mutationInFlight;
        boolean hasRow = activeGuard && selectedRow != null;
        boolean hasIdentity = hasRow && selectedRow.identity() != null;
        boolean isActiveIdentity = hasIdentity && selectedRow.identity().getStatus() == IdentityStatus.ACTIVE;

        issueButton.setEnabled(hasRow && !hasIdentity);
        refreshSnapshotButton.setEnabled(hasIdentity);
        revokeButton.setEnabled(hasIdentity && isActiveIdentity);
        reactivateButton.setEnabled(hasIdentity && !isActiveIdentity);
        exportPngButton.setEnabled(selectedRow != null && selectedRow.identity() != null && !exportInFlight);
    }

    void issuePassport() {
        if (mutationInFlight || selectedRow == null) {
            return;
        }
        long productId = selectedRow.product().getId();
        setMutationBusy(true);
        AsyncTaskRunner.run(this, "Issuing digital passport",
                () -> identityService.issuePassport(productId),
                saved -> refreshData(),
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    void refreshSnapshot() {
        if (mutationInFlight || selectedRow == null) {
            return;
        }
        long productId = selectedRow.product().getId();
        setMutationBusy(true);
        AsyncTaskRunner.run(this, "Refreshing passport snapshot",
                () -> identityService.refreshPassportSnapshot(productId),
                saved -> refreshData(),
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    void revokePassport() {
        if (mutationInFlight || selectedRow == null) {
            return;
        }
        long productId = selectedRow.product().getId();
        setMutationBusy(true);
        AsyncTaskRunner.run(this, "Revoking passport",
                () -> identityService.revokePassport(productId),
                saved -> refreshData(),
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    void reactivatePassport() {
        if (mutationInFlight || selectedRow == null) {
            return;
        }
        long productId = selectedRow.product().getId();
        setMutationBusy(true);
        AsyncTaskRunner.run(this, "Reactivating passport",
                () -> identityService.reactivatePassport(productId),
                saved -> refreshData(),
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    void exportPng() {
        if (exportInFlight || selectedRow == null || selectedRow.identity() == null) {
            return;
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Export Offline QR Passport PNG");
        chooser.setFileFilter(new FileNameExtensionFilter("PNG Image (*.png)", "png"));
        chooser.setSelectedFile(new File(selectedRow.identity().getPassportCode() + ".png"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path dest = chooser.getSelectedFile().toPath();
        if (!dest.getFileName().toString().toLowerCase().endsWith(".png")) {
            dest = dest.resolveSibling(dest.getFileName() + ".png");
        }
        exportPngToPath(selectedRow.product().getId(), dest, true);
    }

    public void exportPngToPath(long productId, Path destinationFile, boolean showConfirmation) {
        if (exportInFlight) {
            return;
        }
        setExportBusy(true);
        AsyncTaskRunner.run(this, "Exporting QR PNG label",
                () -> qrCodeService.exportQrPng(productId, destinationFile, QrCodeService.DEFAULT_QR_SIZE_PX),
                written -> {
                    if (showConfirmation) {
                        JOptionPane.showMessageDialog(this,
                                "QR passport PNG exported successfully:\n" + written,
                                "QR Export Complete", JOptionPane.INFORMATION_MESSAGE);
                    }
                },
                statusSink,
                onAuthLost,
                () -> setExportBusy(false));
    }

    public record ProductIdentityRow(Product product, DigitalIdentity identity, boolean stale) {
    }
}
