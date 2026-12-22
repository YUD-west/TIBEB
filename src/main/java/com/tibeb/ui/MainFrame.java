package com.tibeb.ui;

import com.tibeb.app.AppContext;
import com.tibeb.service.AdminSummary;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Main TIBEB Desktop shell hosting Visitor Discovery (#7, #8) and Admin (#1-#6, #9, #10) workspaces.
 */
public class MainFrame extends JFrame {

    public static final String CARD_HOME = "home";
    public static final String CARD_CATALOGUE = "catalogue";
    public static final String CARD_STORY = "story";
    public static final String CARD_ARTISANS = "artisans";
    public static final String CARD_ORIGINS = "origins";
    public static final String CARD_PRODUCTS = "products";
    public static final String CARD_STORIES = "stories";
    public static final String CARD_QR = "qr";
    public static final String CARD_SALES = "sales";
    public static final String CARD_ADMIN = "admin";

    private final AppContext context;

    final JLabel modePillLabel = new JLabel("Visitor Mode (Read-Only)");
    final JButton signInButton = TibebTheme.createGoldButton("Admin Sign In");
    final JButton setupAdminButton = TibebTheme.createGoldButton("First-Run Admin Setup");
    final JButton changePasswordButton = TibebTheme.createSecondaryButton("Change Password");
    final JButton visitorModeButton = TibebTheme.createSecondaryButton("Return to Visitor Mode");
    final JLabel statusBarLabel = new JLabel("Offline Local Storage Ready");

    final JPanel headerWrapper = new JPanel(new BorderLayout());
    final JPanel sidebar = new JPanel();
    final JPanel statusBar = new JPanel(new BorderLayout());
    final JPanel adminNavSection = new JPanel();
    final CardLayout cardLayout = new CardLayout();
    final JPanel workspaceCards = new JPanel(cardLayout);

    final Map<String, JButton> navButtons = new LinkedHashMap<>();
    final Map<String, TibebView> views = new LinkedHashMap<>();

    final HomeLandingPanel homeLandingPanel;
    final CataloguePanel cataloguePanel;
    final ProductStoryPanel productStoryPanel;
    final ArtisansPanel artisansPanel;
    final OriginsAndCategoriesPanel originsPanel;
    final ProductsPanel productsPanel;
    final ArtisanStoriesPanel storiesPanel;
    final DigitalIdentityQrPanel qrPanel;
    final SalesPanel salesPanel;
    final AdminReportsPanel adminReportsPanel;

    private String currentCard = CARD_HOME;
    private boolean cachedHasAnyAdmin;
    private boolean adminPresenceCheckInFlight;
    private boolean adminPresenceCheckQueued;
    private boolean adminLoginCheckInFlight;
    private boolean firstAdminSetupInFlight;
    private boolean disposed;

    public MainFrame(AppContext context) {
        super("TIBEB — Ethiopian Artisan Digital Identity & Craft Storytelling Platform");
        this.context = context;

        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setIconImages(TibebBrandIcon.renderWindowIcons());
        setMinimumSize(new Dimension(1120, 720));
        setSize(new Dimension(1320, 820));
        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(TibebTheme.IVORY);
        setContentPane(root);

        // Top Header + Ethiopian Geometric Banner
        headerWrapper.setBackground(TibebTheme.FOREST_GREEN);

        JPanel headerBar = new JPanel(new BorderLayout(12, 0));
        headerBar.setBackground(TibebTheme.FOREST_GREEN);
        headerBar.setBorder(BorderFactory.createEmptyBorder(10, 16, 10, 16));

        JPanel brandBox = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        brandBox.setOpaque(false);
        JLabel iconLabel = new JLabel(new ImageIcon(TibebBrandIcon.renderImage(36)));
        JLabel brandTitle = new JLabel("<html><span style='color:#FAF7F0;font-size:16px;font-weight:bold;'>TIBEB</span>"
                + " &nbsp;<span style='color:#F3E7C3;font-size:11px;'>Ethiopian Craft Digital Identity &amp; Heritage</span></html>");
        brandBox.add(iconLabel);
        brandBox.add(brandTitle);
        headerBar.add(brandBox, BorderLayout.WEST);

        JPanel authControls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 2));
        authControls.setOpaque(false);
        modePillLabel.setOpaque(true);
        modePillLabel.setFont(TibebTheme.FONT_BOLD);
        modePillLabel.setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 10));
        authControls.add(modePillLabel);
        authControls.add(setupAdminButton);
        authControls.add(signInButton);
        authControls.add(changePasswordButton);
        authControls.add(visitorModeButton);
        headerBar.add(authControls, BorderLayout.EAST);

        headerWrapper.add(headerBar, BorderLayout.CENTER);
        headerWrapper.add(new TibebPatternBanner(10), BorderLayout.SOUTH);
        root.add(headerWrapper, BorderLayout.NORTH);

        // Left Sidebar Navigation
        sidebar.setLayout(new BoxLayout(sidebar, BoxLayout.Y_AXIS));
        sidebar.setBackground(TibebTheme.WARM_PARCHMENT);
        sidebar.setPreferredSize(new Dimension(240, 600));
        sidebar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 0, 1, TibebTheme.BORDER_SAND),
                BorderFactory.createEmptyBorder(14, 10, 14, 10)));

        sidebar.add(createSidebarHeading("DISCOVERY (VISITOR & ADMIN)"));
        sidebar.add(Box.createVerticalStrut(6));
        addNavButton(sidebar, CARD_HOME, "Home Overview");
        addNavButton(sidebar, CARD_CATALOGUE, "Product Catalogue (#8)");
        addNavButton(sidebar, CARD_STORY, "Product Story Access (#7)");
        sidebar.add(Box.createVerticalStrut(14));

        adminNavSection.setLayout(new BoxLayout(adminNavSection, BoxLayout.Y_AXIS));
        adminNavSection.setOpaque(false);
        adminNavSection.setAlignmentX(Component.LEFT_ALIGNMENT);
        adminNavSection.add(createSidebarHeading("ADMINISTRATION"));
        adminNavSection.add(Box.createVerticalStrut(6));
        addNavButton(adminNavSection, CARD_ARTISANS, "Artisans (#1)");
        addNavButton(adminNavSection, CARD_ORIGINS, "Origins & Categories (#3)");
        addNavButton(adminNavSection, CARD_PRODUCTS, "Products (#2)");
        addNavButton(adminNavSection, CARD_STORIES, "Artisan Stories (#4)");
        addNavButton(adminNavSection, CARD_QR, "Digital Identity & QR (#5/#6)");
        addNavButton(adminNavSection, CARD_SALES, "Sales & Records (#9)");
        addNavButton(adminNavSection, CARD_ADMIN, "Reports, Admin & Backup (#10)");
        sidebar.add(adminNavSection);
        sidebar.add(Box.createVerticalGlue());

        JLabel offlineBadge = new JLabel("<html><span style='color:#5C645E;font-size:11px;'>Offline Local Mode<br/>SQLite: "
                + TibebTheme.escapeHtml(context.databaseManager().getDatabasePath().getFileName().toString())
                + "</span></html>");
        offlineBadge.setAlignmentX(Component.LEFT_ALIGNMENT);
        sidebar.add(offlineBadge);
        root.add(sidebar, BorderLayout.WEST);

        // Workspace Panels
        productStoryPanel = new ProductStoryPanel(context.productStoryAccessService(), this::setStatus);
        cataloguePanel = new CataloguePanel(context.catalogueService(), this::setStatus, productId -> {
            showCard(CARD_STORY, false);
            productStoryPanel.loadByProductId(productId);
        });
        homeLandingPanel = new HomeLandingPanel(
                this::showCard,
                this::handleHomeSmartSearch,
                this::handleHomeAdminAuthAction);
        artisansPanel = new ArtisansPanel(context.artisanService(), this::setStatus, this::syncSessionUi);
        originsPanel = new OriginsAndCategoriesPanel(
                context.craftOriginService(), context.craftCategoryService(), this::setStatus, this::syncSessionUi);
        productsPanel = new ProductsPanel(
                context.productService(), context.artisanService(), context.craftOriginService(),
                this::setStatus, this::syncSessionUi);
        storiesPanel = new ArtisanStoriesPanel(
                context.artisanStoryService(), context.artisanService(), context.productService(),
                this::setStatus, this::syncSessionUi);
        qrPanel = new DigitalIdentityQrPanel(
                context.digitalIdentityService(), context.qrCodeService(), context.productService(),
                this::setStatus, this::syncSessionUi);
        salesPanel = new SalesPanel(
                context.salesService(), context.productService(), this::setStatus, this::syncSessionUi);
        adminReportsPanel = new AdminReportsPanel(
                context.reportService(), context.authService(), context.backupService(),
                context.databaseManager().getDatabasePath(), context.databaseManager().getBackupsDirectory(),
                this::setStatus, this::syncSessionUi);

        registerCard(CARD_HOME, homeLandingPanel);
        registerCard(CARD_CATALOGUE, cataloguePanel);
        registerCard(CARD_STORY, productStoryPanel);
        registerCard(CARD_ARTISANS, artisansPanel);
        registerCard(CARD_ORIGINS, originsPanel);
        registerCard(CARD_PRODUCTS, productsPanel);
        registerCard(CARD_STORIES, storiesPanel);
        registerCard(CARD_QR, qrPanel);
        registerCard(CARD_SALES, salesPanel);
        registerCard(CARD_ADMIN, adminReportsPanel);

        root.add(workspaceCards, BorderLayout.CENTER);

        // Bottom Status Bar
        statusBar.setBackground(TibebTheme.WARM_PARCHMENT);
        statusBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, TibebTheme.BORDER_SAND),
                BorderFactory.createEmptyBorder(5, 14, 5, 14)));
        statusBarLabel.setFont(TibebTheme.FONT_SMALL);
        statusBarLabel.setForeground(TibebTheme.MUTED_SLATE);
        statusBar.add(statusBarLabel, BorderLayout.WEST);
        root.add(statusBar, BorderLayout.SOUTH);

        signInButton.addActionListener(e -> openAdminLogin());
        setupAdminButton.addActionListener(e -> openFirstAdminSetup());
        changePasswordButton.addActionListener(e -> {
            AuthDialogs.showChangePassword(this, context.authService(), this::setStatus, this::syncSessionUi);
            syncSessionUi();
        });
        visitorModeButton.addActionListener(e -> {
            context.authService().logout();
            setStatus("Returned to Visitor Mode (Read-Only).");
            syncSessionUi();
        });

        syncSessionUi();
        showCard(CARD_HOME);
    }

    private void handleHomeAdminAuthAction() {
        if (context.authService().getCurrentAdmin().isPresent()) {
            context.authService().logout();
            setStatus("Returned to Visitor Mode (Read-Only).");
            syncSessionUi();
        } else {
            openAdminLogin();
        }
    }

    private void handleHomeSmartSearch(String query) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) {
            return;
        }
        if (HomeLandingPanel.isDirectStoryQuery(q)) {
            showCard(CARD_STORY, false);
            if (q.toUpperCase(java.util.Locale.ROOT).startsWith("SKU-")) {
                productStoryPanel.lookupBySku(q);
            } else {
                productStoryPanel.lookupByPassportCode(q);
            }
        } else {
            showCard(CARD_CATALOGUE, false);
            cataloguePanel.searchForKeyword(q);
        }
    }

    public void checkFirstRunSetupPrompt() {
        AsyncTaskRunner.run(this, "Checking administrator initialization",
                () -> context.authService().hasAnyAdministrator(),
                hasAdmin -> {
                    if (disposed) {
                        return;
                    }
                    this.cachedHasAnyAdmin = hasAdmin;
                    applySessionUi(context.authService().getCurrentAdmin(), hasAdmin);
                    if (!hasAdmin && !firstAdminSetupInFlight && context.authService().getCurrentAdmin().isEmpty()) {
                        openFirstAdminSetup();
                    }
                },
                this::setStatus,
                this::syncSessionUi);
    }

    public void openFirstAdminSetup() {
        if (disposed || firstAdminSetupInFlight) {
            return;
        }
        firstAdminSetupInFlight = true;
        setAuthActionTriggersEnabled(false);
        try {
            AdminSummary admin = AuthDialogs.showFirstAdminSetup(this, context.authService(), this::setStatus);
            if (admin != null) {
                this.cachedHasAnyAdmin = true;
                setStatus("Initial administrator created and signed in: " + admin.fullName());
            }
            syncSessionUi();
        } finally {
            firstAdminSetupInFlight = false;
            setAuthActionTriggersEnabled(true);
        }
    }

    public void openAdminLogin() {
        if (adminLoginCheckInFlight) {
            return;
        }
        adminLoginCheckInFlight = true;
        setAuthActionTriggersEnabled(false);
        AsyncTaskRunner.run(this, "Checking administrator status",
                () -> context.authService().hasAnyAdministrator(),
                hasAnyAdmin -> {
                    this.cachedHasAnyAdmin = hasAnyAdmin;
                    applySessionUi(context.authService().getCurrentAdmin(), hasAnyAdmin);
                    if (!hasAnyAdmin) {
                        openFirstAdminSetup();
                    } else {
                        AdminSummary admin = AuthDialogs.showLogin(this, context.authService(), this::setStatus);
                        if (admin != null) {
                            this.cachedHasAnyAdmin = true;
                            setStatus("Signed in as Administrator: " + admin.fullName());
                        }
                        syncSessionUi();
                    }
                },
                this::setStatus,
                this::syncSessionUi,
                () -> {
                    adminLoginCheckInFlight = false;
                    setAuthActionTriggersEnabled(true);
                });
    }

    public void syncSessionUi() {
        Optional<AdminSummary> current = context.authService().getCurrentAdmin();
        if (current.isPresent()) {
            this.cachedHasAnyAdmin = true;
        }
        applySessionUi(current, this.cachedHasAnyAdmin);
        if (current.isEmpty()) {
            refreshAdminPresenceAsync();
        }
    }

    private void refreshAdminPresenceAsync() {
        if (disposed) {
            return;
        }
        if (adminPresenceCheckInFlight) {
            adminPresenceCheckQueued = true;
            return;
        }
        adminPresenceCheckInFlight = true;
        AsyncTaskRunner.run(null, "Refreshing administrator availability",
                () -> context.authService().hasAnyAdministrator(),
                hasAnyAdmin -> {
                    if (disposed) {
                        return;
                    }
                    Optional<AdminSummary> live = context.authService().getCurrentAdmin();
                    boolean resolved = live.isPresent() || hasAnyAdmin;
                    if (resolved != this.cachedHasAnyAdmin) {
                        this.cachedHasAnyAdmin = resolved;
                        applySessionUi(live, resolved);
                    }
                },
                null,
                null,
                () -> {
                    adminPresenceCheckInFlight = false;
                    if (adminPresenceCheckQueued && !disposed) {
                        adminPresenceCheckQueued = false;
                        refreshAdminPresenceAsync();
                    }
                });
    }

    private void setAuthActionTriggersEnabled(boolean enabled) {
        setupAdminButton.setEnabled(enabled);
        signInButton.setEnabled(enabled);
        homeLandingPanel.adminBtn.setEnabled(enabled);
    }

    private void applySessionUi(Optional<AdminSummary> current, boolean hasAnyAdmin) {
        boolean isAdmin = current.isPresent();

        if (isAdmin) {
            AdminSummary a = current.get();
            modePillLabel.setText("Administrator: " + a.fullName() + " (" + a.username() + ")");
            modePillLabel.setBackground(TibebTheme.SOFT_GOLD);
            modePillLabel.setForeground(TibebTheme.CHARCOAL_INK);
        } else {
            modePillLabel.setText("Visitor Mode (Read-Only)");
            modePillLabel.setBackground(TibebTheme.DEEP_MOSS);
            modePillLabel.setForeground(TibebTheme.IVORY);
        }

        setupAdminButton.setVisible(!isAdmin && !hasAnyAdmin);
        signInButton.setVisible(!isAdmin && hasAnyAdmin);
        changePasswordButton.setVisible(isAdmin);
        visitorModeButton.setVisible(isAdmin);
        adminNavSection.setVisible(isAdmin);
        homeLandingPanel.syncAuthState(current, hasAnyAdmin);

        if (!isAdmin && !CARD_HOME.equals(currentCard)
                && !CARD_CATALOGUE.equals(currentCard) && !CARD_STORY.equals(currentCard)) {
            showCard(CARD_CATALOGUE);
        }
        revalidate();
        repaint();
    }

    public void showCard(String cardId) {
        showCard(cardId, true);
    }

    private void showCard(String cardId, boolean refreshView) {
        String previousCard = this.currentCard;
        this.currentCard = cardId;
        boolean isHome = CARD_HOME.equals(cardId);
        if (!isHome && CARD_HOME.equals(previousCard)) {
            homeLandingPanel.resetSearch();
        }
        headerWrapper.setVisible(!isHome);
        sidebar.setVisible(!isHome);
        statusBar.setVisible(!isHome);
        if (isHome) {
            homeLandingPanel.startAnimation();
        } else {
            homeLandingPanel.stopAnimation();
        }
        cardLayout.show(workspaceCards, cardId);
        for (Map.Entry<String, JButton> entry : navButtons.entrySet()) {
            boolean active = entry.getKey().equals(cardId);
            JButton btn = entry.getValue();
            btn.setBackground(active ? TibebTheme.FOREST_GREEN : TibebTheme.CARD_WHITE);
            btn.setForeground(active ? TibebTheme.IVORY : TibebTheme.CHARCOAL_INK);
            btn.setFont(active ? TibebTheme.FONT_BOLD : TibebTheme.FONT_BODY);
        }
        if (refreshView) {
            TibebView view = views.get(cardId);
            if (view != null) {
                view.refreshData();
            }
        }
        revalidate();
        repaint();
    }

    public HomeLandingPanel homeLandingPanel() {
        return homeLandingPanel;
    }

    @Override
    public void dispose() {
        this.disposed = true;
        homeLandingPanel.disposeResources();
        super.dispose();
    }

    public String getCurrentCard() {
        return currentCard;
    }

    public CataloguePanel cataloguePanel() {
        return cataloguePanel;
    }

    public ProductStoryPanel productStoryPanel() {
        return productStoryPanel;
    }

    public ArtisansPanel artisansPanel() {
        return artisansPanel;
    }

    public OriginsAndCategoriesPanel originsPanel() {
        return originsPanel;
    }

    public ProductsPanel productsPanel() {
        return productsPanel;
    }

    public ArtisanStoriesPanel storiesPanel() {
        return storiesPanel;
    }

    public DigitalIdentityQrPanel qrPanel() {
        return qrPanel;
    }

    public SalesPanel salesPanel() {
        return salesPanel;
    }

    public AdminReportsPanel adminReportsPanel() {
        return adminReportsPanel;
    }

    void setStatus(String message) {
        if (message != null && !message.isBlank()) {
            statusBarLabel.setText(message);
        }
    }

    private void registerCard(String cardId, JPanel panel) {
        workspaceCards.add(panel, cardId);
        if (panel instanceof TibebView v) {
            views.put(cardId, v);
        }
    }

    private void addNavButton(JPanel parent, String cardId, String label) {
        JButton btn = new JButton(label);
        btn.setHorizontalAlignment(SwingConstants.LEFT);
        btn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        btn.setPreferredSize(new Dimension(216, 36));
        btn.setAlignmentX(Component.LEFT_ALIGNMENT);
        btn.setFocusPainted(false);
        btn.setBackground(TibebTheme.CARD_WHITE);
        btn.setForeground(TibebTheme.CHARCOAL_INK);
        btn.addActionListener(e -> showCard(cardId));
        navButtons.put(cardId, btn);
        parent.add(btn);
        parent.add(Box.createVerticalStrut(5));
    }

    private static JLabel createSidebarHeading(String text) {
        JLabel label = new JLabel(text);
        label.setFont(TibebTheme.FONT_SMALL);
        label.setForeground(TibebTheme.MUTED_SLATE);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        return label;
    }
}
