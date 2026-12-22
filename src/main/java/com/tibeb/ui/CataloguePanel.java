package com.tibeb.ui;

import com.tibeb.domain.Artisan;
import com.tibeb.domain.CatalogueFilter;
import com.tibeb.domain.CatalogueItemView;
import com.tibeb.domain.CraftCategory;
import com.tibeb.domain.CraftOrigin;
import com.tibeb.domain.ProductStatus;
import com.tibeb.service.CatalogueService;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.LongConsumer;

/**
 * Functionality #8: Visitor & Admin Product Catalogue and Multi-Criteria Search.
 */
public class CataloguePanel extends JPanel implements TibebView {

    private final CatalogueService catalogueService;
    private final Consumer<String> statusSink;
    private final LongConsumer openStoryCallback;

    final JTextField keywordField = new JTextField(18);
    final JTextField regionField = new JTextField(12);
    final JComboBox<ComboItem<CraftCategory>> categoryCombo = new JComboBox<>();
    final JComboBox<ComboItem<CraftOrigin>> originCombo = new JComboBox<>();
    final JComboBox<ComboItem<Artisan>> artisanCombo = new JComboBox<>();
    final JComboBox<ComboItem<ProductStatus>> statusCombo = new JComboBox<>();

    final JButton searchButton = TibebTheme.createPrimaryButton("Search Catalogue");
    final JButton clearButton = TibebTheme.createSecondaryButton("Clear Filters");
    final JButton openStoryButton = TibebTheme.createGoldButton("Open Product Story & Passport (#7)");

    final DefaultTableModel tableModel;
    final JTable table;
    final JLabel countLabel = new JLabel("Showing 0 products");
    private List<CatalogueItemView> currentRows = List.of();
    private long searchGeneration;

    public CataloguePanel(CatalogueService catalogueService,
                          Consumer<String> statusSink,
                          LongConsumer openStoryCallback) {
        this.catalogueService = catalogueService;
        this.statusSink = statusSink;
        this.openStoryCallback = openStoryCallback;

        setLayout(new BorderLayout(0, 12));
        setBackground(TibebTheme.IVORY);
        setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));

        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        header.add(TibebTheme.createScreenTitle(
                "Product Catalogue & Search",
                "Functionality #8 — Browse offline heritage crafts by keyword, category, origin, region, artisan, or status"),
                BorderLayout.WEST);
        add(header, BorderLayout.NORTH);

        JPanel filterCard = TibebTheme.createCardPanel("Search & Filter Criteria");
        JPanel grid = new JPanel(new GridBagLayout());
        grid.setOpaque(false);

        addFilterCell(grid, 0, 0, "Keyword:", keywordField);
        addFilterCell(grid, 2, 0, "Region:", regionField);
        addFilterCell(grid, 4, 0, "Status:", statusCombo);

        addFilterCell(grid, 0, 1, "Category:", categoryCombo);
        addFilterCell(grid, 2, 1, "Origin:", originCombo);
        addFilterCell(grid, 4, 1, "Artisan:", artisanCombo);

        JPanel filterButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        filterButtons.setOpaque(false);
        filterButtons.add(clearButton);
        filterButtons.add(searchButton);

        GridBagConstraints btnGbc = new GridBagConstraints();
        btnGbc.gridx = 0;
        btnGbc.gridy = 2;
        btnGbc.gridwidth = 6;
        btnGbc.anchor = GridBagConstraints.EAST;
        btnGbc.insets = new Insets(6, 0, 0, 0);
        grid.add(filterButtons, btnGbc);

        filterCard.add(grid, BorderLayout.CENTER);

        String[] columns = {
                "ID", "SKU", "Product Name", "Category", "Origin", "Region",
                "Artisan", "Unit Price", "Status", "Passport Code", "Identity Status"
        };
        tableModel = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        table = new JTable(tableModel);
        TibebTheme.styleTable(table);
        table.getColumnModel().getColumn(0).setMaxWidth(55);
        table.getColumnModel().getColumn(8).setCellRenderer(new TibebTheme.StatusBadgeRenderer());
        table.getColumnModel().getColumn(10).setCellRenderer(new TibebTheme.StatusBadgeRenderer());

        JPanel resultsCard = TibebTheme.createCardPanel("Catalogue Results");
        resultsCard.add(TibebTheme.wrapScroll(table), BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);
        countLabel.setFont(TibebTheme.FONT_SMALL);
        countLabel.setForeground(TibebTheme.MUTED_SLATE);
        openStoryButton.setEnabled(false);
        footer.add(countLabel, BorderLayout.WEST);
        footer.add(openStoryButton, BorderLayout.EAST);
        resultsCard.add(footer, BorderLayout.SOUTH);

        JPanel body = new JPanel(new BorderLayout(0, 12));
        body.setOpaque(false);
        body.add(filterCard, BorderLayout.NORTH);
        body.add(resultsCard, BorderLayout.CENTER);
        add(body, BorderLayout.CENTER);

        statusCombo.addItem(new ComboItem<>(null, "All Statuses", null));
        for (ProductStatus st : ProductStatus.values()) {
            statusCombo.addItem(new ComboItem<>(null, st.name(), st));
        }

        searchButton.addActionListener(e -> executeSearch());
        keywordField.addActionListener(e -> executeSearch());
        regionField.addActionListener(e -> executeSearch());
        clearButton.addActionListener(e -> {
            keywordField.setText("");
            regionField.setText("");
            categoryCombo.setSelectedIndex(0);
            originCombo.setSelectedIndex(0);
            artisanCombo.setSelectedIndex(0);
            statusCombo.setSelectedIndex(0);
            executeSearch();
        });
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                openStoryButton.setEnabled(table.getSelectedRow() >= 0);
            }
        });
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && table.getSelectedRow() >= 0) {
                    openSelectedProductStory();
                }
            }
        });
        openStoryButton.addActionListener(e -> openSelectedProductStory());
    }

    private void openSelectedProductStory() {
        int row = table.getSelectedRow();
        if (row >= 0 && row < currentRows.size() && openStoryCallback != null) {
            openStoryCallback.accept(currentRows.get(row).productId());
        }
    }

    @Override
    public void refreshData() {
        long gen = ++searchGeneration;
        CatalogueFilter filter = buildFilter();
        AsyncTaskRunner.run(this, "Loading catalogue filters & results",
                () -> new FilterSnapshot(
                        catalogueService.listActiveCategories(),
                        catalogueService.listSelectableOrigins(),
                        catalogueService.listActiveArtisans(),
                        catalogueService.search(filter)),
                snap -> {
                    if (gen != searchGeneration) {
                        return;
                    }
                    populateFilters(snap);
                    applyRows(snap.rows());
                },
                statusSink,
                null);
    }

    public void searchForKeyword(String keyword) {
        keywordField.setText(keyword == null ? "" : keyword.trim());
        regionField.setText("");
        if (categoryCombo.getItemCount() > 0) categoryCombo.setSelectedIndex(0);
        if (originCombo.getItemCount() > 0) originCombo.setSelectedIndex(0);
        if (artisanCombo.getItemCount() > 0) artisanCombo.setSelectedIndex(0);
        if (statusCombo.getItemCount() > 0) statusCombo.setSelectedIndex(0);
        refreshData();
    }

    public void executeSearch() {
        long gen = ++searchGeneration;
        CatalogueFilter filter = buildFilter();
        AsyncTaskRunner.run(this, "Searching catalogue",
                () -> catalogueService.search(filter),
                rows -> {
                    if (gen != searchGeneration) {
                        return;
                    }
                    applyRows(rows);
                },
                statusSink,
                null);
    }

    CatalogueFilter buildFilter() {
        ComboItem<CraftCategory> cat = getSelected(categoryCombo);
        ComboItem<CraftOrigin> org = getSelected(originCombo);
        ComboItem<Artisan> art = getSelected(artisanCombo);
        ComboItem<ProductStatus> st = getSelected(statusCombo);
        return new CatalogueFilter(
                keywordField.getText(),
                cat != null ? cat.id() : null,
                org != null ? org.id() : null,
                regionField.getText(),
                art != null ? art.id() : null,
                st != null ? st.value() : null);
    }

    private void populateFilters(FilterSnapshot snap) {
        Long prevCat = getSelectedId(categoryCombo);
        categoryCombo.removeAllItems();
        categoryCombo.addItem(new ComboItem<>(null, "All Active Categories", null));
        for (CraftCategory c : snap.categories()) {
            categoryCombo.addItem(new ComboItem<>(c.getId(), c.getName(), c));
        }
        restoreComboById(categoryCombo, prevCat);

        Long prevOrg = getSelectedId(originCombo);
        originCombo.removeAllItems();
        originCombo.addItem(new ComboItem<>(null, "All Active Origins", null));
        for (CraftOrigin o : snap.origins()) {
            originCombo.addItem(new ComboItem<>(o.getId(), o.getOriginName() + " (" + o.getRegion() + ")", o));
        }
        restoreComboById(originCombo, prevOrg);

        Long prevArt = getSelectedId(artisanCombo);
        artisanCombo.removeAllItems();
        artisanCombo.addItem(new ComboItem<>(null, "All Active Artisans", null));
        for (Artisan a : snap.artisans()) {
            artisanCombo.addItem(new ComboItem<>(a.getId(), a.getFullName() + " (" + a.getArtisanCode() + ")", a));
        }
        restoreComboById(artisanCombo, prevArt);
    }

    private void applyRows(List<CatalogueItemView> rows) {
        this.currentRows = rows == null ? List.of() : List.copyOf(rows);
        tableModel.setRowCount(0);
        for (CatalogueItemView item : this.currentRows) {
            tableModel.addRow(new Object[]{
                    item.productId(),
                    item.productSku(),
                    item.productName(),
                    item.craftCategoryName(),
                    item.originName(),
                    item.originRegion(),
                    item.artisanName(),
                    item.unitPrice().toEtbFormatted(),
                    item.productStatus().name(),
                    item.passportCode() == null || item.passportCode().isBlank() ? "Not Issued" : item.passportCode(),
                    item.identityStatus() == null ? "NONE" : item.identityStatus().name()
            });
        }
        countLabel.setText("Showing " + this.currentRows.size() + " product(s)");
        openStoryButton.setEnabled(false);
    }

    private static <T> ComboItem<T> getSelected(JComboBox<ComboItem<T>> combo) {
        Object item = combo.getSelectedItem();
        if (item instanceof ComboItem<?> ci) {
            @SuppressWarnings("unchecked")
            ComboItem<T> cast = (ComboItem<T>) ci;
            return cast;
        }
        return null;
    }

    private static <T> Long getSelectedId(JComboBox<ComboItem<T>> combo) {
        ComboItem<T> ci = getSelected(combo);
        return ci != null ? ci.id() : null;
    }

    private static <T> void restoreComboById(JComboBox<ComboItem<T>> combo, Long id) {
        if (id == null) {
            combo.setSelectedIndex(0);
            return;
        }
        for (int i = 0; i < combo.getItemCount(); i++) {
            if (id.equals(combo.getItemAt(i).id())) {
                combo.setSelectedIndex(i);
                return;
            }
        }
        combo.setSelectedIndex(0);
    }

    private static void addFilterCell(JPanel panel, int col, int row, String labelText, java.awt.Component comp) {
        GridBagConstraints lg = new GridBagConstraints();
        lg.gridx = col;
        lg.gridy = row;
        lg.anchor = GridBagConstraints.WEST;
        lg.insets = new Insets(4, 6, 4, 6);
        JLabel label = new JLabel(labelText);
        label.setFont(TibebTheme.FONT_BOLD);
        panel.add(label, lg);

        GridBagConstraints fg = new GridBagConstraints();
        fg.gridx = col + 1;
        fg.gridy = row;
        fg.weightx = 1.0;
        fg.fill = GridBagConstraints.HORIZONTAL;
        fg.insets = new Insets(4, 0, 4, 12);
        panel.add(comp, fg);
    }

    private record FilterSnapshot(
            List<CraftCategory> categories,
            List<CraftOrigin> origins,
            List<Artisan> artisans,
            List<CatalogueItemView> rows) {
    }
}
