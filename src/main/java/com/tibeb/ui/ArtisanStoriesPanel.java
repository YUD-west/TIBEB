package com.tibeb.ui;

import com.tibeb.domain.Artisan;
import com.tibeb.domain.ArtisanStory;
import com.tibeb.domain.Product;
import com.tibeb.domain.StoryType;
import com.tibeb.service.ArtisanService;
import com.tibeb.service.ArtisanStoryService;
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
 * Functionality #4: Administrator Artisan Story Management (Artisan-general and Product-linked stories).
 */
public class ArtisanStoriesPanel extends JPanel implements TibebView {

    private final ArtisanStoryService storyService;
    private final ArtisanService artisanService;
    private final ProductService productService;
    private final Consumer<String> statusSink;
    private final Runnable onAuthLost;

    final JComboBox<ComboItem<Artisan>> filterArtisanCombo = new JComboBox<>();
    final DefaultTableModel tableModel;
    final JTable table;

    final JComboBox<ComboItem<Artisan>> artisanCombo = new JComboBox<>();
    final JComboBox<ComboItem<Product>> productCombo = new JComboBox<>();
    final JTextField titleField = new JTextField(22);
    final JComboBox<StoryType> storyTypeCombo = new JComboBox<>(StoryType.values());
    final JTextArea narrativeArea = new JTextArea(6, 24);

    final JButton createButton = TibebTheme.createPrimaryButton("Create Story");
    final JButton updateButton = TibebTheme.createGoldButton("Save Changes");
    final JButton deleteButton = TibebTheme.createDangerButton("Delete");
    final JButton clearButton = TibebTheme.createSecondaryButton("Clear");

    private List<Artisan> artisans = List.of();
    private List<Product> products = List.of();
    private Map<Long, Artisan> artisanMap = Map.of();
    private Map<Long, Product> productMap = Map.of();
    private List<ArtisanStory> stories = List.of();
    private ArtisanStory selectedStory;
    private boolean mutationInFlight;

    public ArtisanStoriesPanel(ArtisanStoryService storyService,
                               ArtisanService artisanService,
                               ProductService productService,
                               Consumer<String> statusSink,
                               Runnable onAuthLost) {
        this.storyService = storyService;
        this.artisanService = artisanService;
        this.productService = productService;
        this.statusSink = statusSink;
        this.onAuthLost = onAuthLost;

        setLayout(new BorderLayout(0, 10));
        setBackground(TibebTheme.IVORY);
        setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.add(TibebTheme.createScreenTitle(
                "Artisan Stories",
                "Functionality #4 — Author craft background, technique, and heritage stories per artisan or product"),
                BorderLayout.WEST);
        JPanel filterBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        filterBar.setOpaque(false);
        filterBar.add(new JLabel("Artisan Scope:"));
        filterBar.add(filterArtisanCombo);
        top.add(filterBar, BorderLayout.EAST);
        add(top, BorderLayout.NORTH);

        tableModel = new DefaultTableModel(
                new String[]{"ID", "Title", "Type", "Artisan", "Linked Product", "Excerpt"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        table = new JTable(tableModel);
        TibebTheme.styleTable(table);
        table.getColumnModel().getColumn(0).setMaxWidth(50);

        JPanel listCard = TibebTheme.createCardPanel("Story Records");
        listCard.add(TibebTheme.wrapScroll(table), BorderLayout.CENTER);

        JPanel formCard = TibebTheme.createCardPanel("Story Editor");
        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        narrativeArea.setLineWrap(true);
        narrativeArea.setWrapStyleWord(true);
        addRow(form, 0, "Artisan *:", artisanCombo);
        addRow(form, 1, "Linked Product:", productCombo);
        addRow(form, 2, "Story Title *:", titleField);
        addRow(form, 3, "Story Type *:", storyTypeCombo);
        addRow(form, 4, "Narrative *:", TibebTheme.wrapScroll(narrativeArea));
        formCard.add(form, BorderLayout.CENTER);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 4));
        btns.setOpaque(false);
        btns.add(clearButton);
        btns.add(deleteButton);
        btns.add(updateButton);
        btns.add(createButton);
        formCard.add(btns, BorderLayout.SOUTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, listCard, formCard);
        split.setResizeWeight(0.52);
        split.setBorder(null);
        split.setOpaque(false);
        add(split, BorderLayout.CENTER);

        filterArtisanCombo.addActionListener(e -> loadStoriesForSelectedFilter());
        artisanCombo.addActionListener(e -> populateProductsForFormArtisan());
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                onRowSelected();
            }
        });

        clearButton.addActionListener(e -> clearForm());
        createButton.addActionListener(e -> createStory());
        updateButton.addActionListener(e -> updateStory());
        deleteButton.addActionListener(e -> deleteStory());
        updateButtons();
    }

    @Override
    public void refreshData() {
        AsyncTaskRunner.run(this, "Loading artisan stories",
                () -> new Snapshot(artisanService.findAll(), productService.findAll()),
                snap -> {
                    this.artisans = snap.artisans();
                    this.products = snap.products();
                    Map<Long, Artisan> am = new HashMap<>();
                    Map<Long, Product> pm = new HashMap<>();

                    Long prevFilterArtisan = selectedId(filterArtisanCombo);
                    Long prevFormArtisan = selectedId(artisanCombo);
                    filterArtisanCombo.removeAllItems();
                    artisanCombo.removeAllItems();
                    for (Artisan a : artisans) {
                        am.put(a.getId(), a);
                        String label = a.getFullName() + " (" + a.getArtisanCode() + ")";
                        filterArtisanCombo.addItem(new ComboItem<>(a.getId(), label, a));
                        artisanCombo.addItem(new ComboItem<>(a.getId(), label, a));
                    }
                    for (Product p : products) {
                        pm.put(p.getId(), p);
                    }
                    this.artisanMap = am;
                    this.productMap = pm;

                    if (prevFilterArtisan != null) {
                        selectCombo(filterArtisanCombo, prevFilterArtisan);
                    }
                    if (prevFormArtisan != null) {
                        selectCombo(artisanCombo, prevFormArtisan);
                    }
                    populateProductsForFormArtisan();
                    loadStoriesForSelectedFilter();
                },
                statusSink,
                onAuthLost);
    }

    private void loadStoriesForSelectedFilter() {
        Long artisanId = selectedId(filterArtisanCombo);
        if (artisanId == null) {
            this.stories = List.of();
            tableModel.setRowCount(0);
            clearForm();
            return;
        }
        AsyncTaskRunner.run(this, "Loading artisan stories",
                () -> storyService.findByArtisanId(artisanId),
                rows -> {
                    this.stories = rows == null ? List.of() : List.copyOf(rows);
                    tableModel.setRowCount(0);
                    for (ArtisanStory st : this.stories) {
                        Artisan a = artisanMap.get(st.getArtisanId());
                        Product p = st.getProductId() != null ? productMap.get(st.getProductId()) : null;
                        String excerpt = st.getNarrative().length() > 60
                                ? st.getNarrative().substring(0, 57) + "..."
                                : st.getNarrative();
                        tableModel.addRow(new Object[]{
                                st.getId(),
                                st.getTitle(),
                                st.getStoryType().name(),
                                a != null ? a.getFullName() : "#" + st.getArtisanId(),
                                p != null ? p.getName() + " (" + p.getProductSku() + ")" : "General Artisan Story",
                                excerpt
                        });
                    }
                    reselect();
                },
                statusSink,
                onAuthLost);
    }

    private void populateProductsForFormArtisan() {
        Long artisanId = selectedId(artisanCombo);
        Long prevProd = selectedId(productCombo);
        productCombo.removeAllItems();
        productCombo.addItem(new ComboItem<>(null, "(General Artisan Story — All Products)", null));
        if (artisanId != null) {
            for (Product p : products) {
                if (artisanId.equals(p.getArtisanId())) {
                    productCombo.addItem(new ComboItem<>(p.getId(), p.getName() + " (" + p.getProductSku() + ")", p));
                }
            }
        }
        if (prevProd != null) {
            selectCombo(productCombo, prevProd);
        }
    }

    private void onRowSelected() {
        int idx = table.getSelectedRow();
        if (idx < 0 || idx >= stories.size()) {
            selectedStory = null;
            updateButtons();
            return;
        }
        ArtisanStory st = stories.get(idx);
        selectedStory = st;
        selectCombo(artisanCombo, st.getArtisanId());
        populateProductsForFormArtisan();
        selectCombo(productCombo, st.getProductId());
        titleField.setText(st.getTitle());
        storyTypeCombo.setSelectedItem(st.getStoryType());
        narrativeArea.setText(st.getNarrative());
        updateButtons();
    }

    private void reselect() {
        if (selectedStory == null || selectedStory.getId() == null) {
            return;
        }
        Long id = selectedStory.getId();
        for (int i = 0; i < stories.size(); i++) {
            if (id.equals(stories.get(i).getId())) {
                table.setRowSelectionInterval(i, i);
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
        createButton.setEnabled(!mutationInFlight);
        updateButton.setEnabled(hasSel);
        deleteButton.setEnabled(hasSel);
    }

    void clearForm() {
        table.clearSelection();
        selectedStory = null;
        if (artisanCombo.getItemCount() > 0) {
            Long fId = selectedId(filterArtisanCombo);
            if (fId != null) {
                selectCombo(artisanCombo, fId);
            }
        }
        populateProductsForFormArtisan();
        productCombo.setSelectedIndex(0);
        titleField.setText("");
        storyTypeCombo.setSelectedItem(StoryType.HERITAGE);
        narrativeArea.setText("");
        updateButtons();
    }

    void createStory() {
        if (mutationInFlight) {
            return;
        }
        ArtisanStory draft = buildDraft(null);
        setMutationBusy(true);
        AsyncTaskRunner.run(this, "Creating story",
                () -> storyService.createStory(draft),
                saved -> {
                    selectedStory = saved;
                    selectCombo(filterArtisanCombo, saved.getArtisanId());
                    loadStoriesForSelectedFilter();
                },
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    void updateStory() {
        if (mutationInFlight || selectedStory == null) {
            return;
        }
        ArtisanStory draft = buildDraft(selectedStory.getId());
        setMutationBusy(true);
        AsyncTaskRunner.run(this, "Updating story",
                () -> storyService.updateStory(draft),
                saved -> {
                    selectedStory = saved;
                    selectCombo(filterArtisanCombo, saved.getArtisanId());
                    loadStoriesForSelectedFilter();
                },
                statusSink,
                onAuthLost,
                () -> setMutationBusy(false));
    }

    void deleteStory() {
        if (mutationInFlight || selectedStory == null) {
            return;
        }
        long id = selectedStory.getId();
        int confirm = JOptionPane.showConfirmDialog(this,
                "Delete story '" + selectedStory.getTitle() + "'?",
                "Confirm Story Deletion", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (confirm != JOptionPane.YES_OPTION || mutationInFlight) {
            return;
        }
        setMutationBusy(true);
        AsyncTaskRunner.run(this, "Deleting story",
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
                selectedId(artisanCombo),
                selectedId(productCombo),
                titleField.getText(),
                (StoryType) storyTypeCombo.getSelectedItem(),
                narrativeArea.getText(),
                null,
                null);
    }

    private static <T> Long selectedId(JComboBox<ComboItem<T>> combo) {
        Object sel = combo.getSelectedItem();
        return sel instanceof ComboItem<?> ci ? ci.id() : null;
    }

    private static <T> void selectCombo(JComboBox<ComboItem<T>> combo, Long id) {
        if (id == null) {
            if (combo.getItemCount() > 0 && combo.getItemAt(0).id() == null) {
                combo.setSelectedIndex(0);
            }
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

    private record Snapshot(List<Artisan> artisans, List<Product> products) {
    }
}
