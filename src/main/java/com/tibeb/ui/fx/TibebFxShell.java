package com.tibeb.ui.fx;

import com.tibeb.app.AppContext;
import com.tibeb.service.AccountSession;
import com.tibeb.service.AdminSummary;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Separator;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.LongConsumer;

/**
 * Main JavaFX 24 application shell coordinating top navigation (#1F120C header + diamond tibeb border),
 * adaptive left sidebar (#3B2218 for Story Access and Admin screens), smart search (Ctrl+F),
 * session synchronization, and role-guarded workspace routing.
 */
public final class TibebFxShell extends StackPane {

    private final AppContext context;
    private final BorderPane layoutRoot = new BorderPane();
    private final Pane floatingOverlay = new Pane();

    // Header controls
    final VBox headerWrapper = new VBox(0);
    final HBox headerBar = new HBox(5);
    final HBox navTabsBar = new HBox(1);
    final MenuButton adminTopMenu = new MenuButton("Manage");
    final FxSmartSearch smartSearch = new FxSmartSearch();
    final Label modePillLabel = new Label("Visitor Mode");
    final Button setupAdminButton = FxTheme.goldButton("First-Run Setup");
    final Button registerButton = FxTheme.headerGhostButton("Create Account");
    final Button signInButton = FxTheme.goldButton("Sign In");
    final Button accountInfoButton = FxTheme.headerGhostButton("Account");
    final Button changePasswordButton = FxTheme.headerGhostButton("Password");
    final Button visitorModeButton = FxTheme.headerGhostButton("Sign Out");
    final HBox authButtonRow = new HBox(5);

    // Floating route hint
    final Label routeHintLabel = new Label();
    final HBox routeHintPill = FxSmartSearch.createRouteHintPill(routeHintLabel);

    // Left sidebar (#3B2218)
    final VBox sidebar = new VBox(4);
    final VBox adminSidebarSection = new VBox(4);
    final Label offlineBadgeLabel = new Label();

    // Center workspace & banners
    final VBox centerHost = new VBox(0);
    final HBox bannerHost = new HBox();
    final StackPane viewContainer = new StackPane();

    // Bottom status bar
    final HBox statusBar = new HBox();
    final Label statusBarLabel = new Label("Offline Local Storage Ready");

    private final Map<FxRoute, Button> topNavButtons = new EnumMap<>(FxRoute.class);
    private final Map<FxRoute, Button> sidebarButtons = new EnumMap<>(FxRoute.class);
    private final Map<FxRoute, Node> registeredScreens = new EnumMap<>(FxRoute.class);

    private FxRoute currentRoute = FxRoute.HOME;
    private boolean cachedHasAnyAdmin;
    private boolean adminPresenceCheckInFlight;
    private boolean adminPresenceCheckQueued;
    private boolean adminLoginCheckInFlight;
    private boolean firstAdminSetupInFlight;
    private boolean disposed;

    private Consumer<String> catalogueSearchSink = q -> {};
    private Consumer<String> storyPassportSink = p -> {};
    private Consumer<String> storySkuSink = s -> {};
    private LongConsumer storyProductIdSink = id -> {};

    public TibebFxShell(AppContext context) {
        this.context = Objects.requireNonNull(context, "context");
        FxFonts.ensureLoaded();
        getStyleClass().add("root");

        buildHeader();
        buildSidebar();
        buildCenterAndStatusBar();
        buildFloatingOverlay();
        registerScreens();

        headerWrapper.setMinWidth(0);
        sidebar.setMinHeight(0);
        centerHost.setMinSize(0, 0);
        viewContainer.setMinSize(0, 0);
        layoutRoot.setMinSize(0, 0);
        layoutRoot.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        layoutRoot.prefWidthProperty().bind(widthProperty());
        layoutRoot.prefHeightProperty().bind(heightProperty());
        floatingOverlay.setMinSize(0, 0);

        layoutRoot.setTop(headerWrapper);
        layoutRoot.setLeft(sidebar);
        layoutRoot.setCenter(centerHost);
        layoutRoot.setBottom(statusBar);

        getChildren().addAll(layoutRoot, floatingOverlay);

        wireActions();
        syncSessionUi();
        navigate(FxRoute.HOME);
    }

    @Override
    protected double computeMinWidth(double height) {
        return 0;
    }

    @Override
    protected double computeMinHeight(double width) {
        return 0;
    }

    private void buildHeader() {
        headerWrapper.getStyleClass().add("tibeb-header-wrapper");
        headerBar.getStyleClass().add("tibeb-header");
        headerBar.setAlignment(Pos.CENTER_LEFT);

        // Brand emblem + TIBEB ጥበብ
        HBox brandBox = new HBox(8);
        brandBox.setAlignment(Pos.CENTER_LEFT);
        brandBox.setStyle("-fx-cursor: hand;");
        Label word = new Label("TIBEB");
        word.getStyleClass().add("tibeb-brand-word");
        Label geez = new Label("ጥበብ");
        geez.getStyleClass().add("tibeb-brand-geez");
        brandBox.getChildren().addAll(TibebVectorArt.brandEmblem(32), word, geez);
        brandBox.setOnMouseClicked(e -> navigate(FxRoute.HOME));

        // Top nav tabs: Home, Catalogue, Story Access + Admin Manage dropdown (visible when signed in)
        navTabsBar.setAlignment(Pos.CENTER_LEFT);
        addTopTab(FxRoute.HOME);
        addTopTab(FxRoute.CATALOGUE);
        addTopTab(FxRoute.STORY);

        adminTopMenu.getStyleClass().add("tibeb-nav-menu-btn");
        for (FxRoute r : FxRoute.values()) {
            if (r == FxRoute.ARTISANS) {
                adminTopMenu.getItems().add(new SeparatorMenuItem());
            }
            MenuItem item;
            if (r.geezLabel() != null) {
                Label enLbl = new Label(r.label());
                enLbl.setStyle("-fx-text-fill: #3B2218; -fx-font-size: 12.5px;");
                Label gLbl = new Label(r.geezLabel());
                gLbl.setStyle("-fx-font-family: 'Noto Sans Ethiopic'; -fx-text-fill: #A8321F; -fx-font-weight: bold; -fx-font-size: 12px;");
                HBox gBox = new HBox(6, enLbl, gLbl);
                gBox.setAlignment(Pos.CENTER_LEFT);
                item = new MenuItem("", gBox);
                item.setText(r.label());
                item.setGraphic(gBox);
            } else {
                item = new MenuItem(r.label());
            }
            item.setOnAction(e -> navigate(r));
            adminTopMenu.getItems().add(item);
        }
        navTabsBar.getChildren().add(adminTopMenu);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        smartSearch.setExpandedWidth(145);
        FxFonts.installEthiopicInputSupport(smartSearch.field());
        modePillLabel.getStyleClass().add("tibeb-mode-pill-visitor");
        modePillLabel.setMaxWidth(210);
        modePillLabel.setMinWidth(48);
        for (Node n : new Node[]{brandBox, navTabsBar, setupAdminButton, registerButton, signInButton, accountInfoButton, changePasswordButton, visitorModeButton}) {
            if (n instanceof Region r) {
                r.setMinWidth(Region.USE_PREF_SIZE);
            }
        }

        authButtonRow.setAlignment(Pos.CENTER_RIGHT);
        authButtonRow.setMinWidth(Region.USE_PREF_SIZE);
        authButtonRow.getChildren().addAll(setupAdminButton, registerButton, signInButton, accountInfoButton, changePasswordButton, visitorModeButton);

        HBox rightCluster = new HBox(4, smartSearch, modePillLabel, authButtonRow);
        rightCluster.setAlignment(Pos.CENTER_RIGHT);
        rightCluster.setMinWidth(Region.USE_PREF_SIZE);

        headerBar.getChildren().addAll(brandBox, navTabsBar, spacer, rightCluster);
        headerWrapper.getChildren().addAll(headerBar, TibebVectorArt.tibebBorder(10));
    }

    private void syncHeaderModePillVisibility() {
        double w = getWidth();
        boolean narrowAndSearchOpen = w > 0 && w < 1260 && smartSearch.isOpen();
        setControlVisible(modePillLabel, !narrowAndSearchOpen);
        modePillLabel.setMaxWidth(w > 0 && w < 1240 ? 210 : 270);
    }

    private void addTopTab(FxRoute route) {
        Button btn = new Button();
        btn.getStyleClass().setAll("tibeb-nav-tab");
        if (route.geezLabel() != null) {
            Label en = new Label(route.label());
            en.getStyleClass().add("tibeb-nav-tab-en");
            Label gz = new Label(route.geezLabel());
            gz.getStyleClass().add("tibeb-nav-tab-geez");
            HBox graphic = new HBox(6, en, gz);
            graphic.setAlignment(Pos.CENTER);
            btn.setGraphic(graphic);
            btn.setAccessibleText(route.label() + " " + route.geezLabel());
        } else {
            btn.setText(route.label());
        }
        btn.setOnAction(e -> navigate(route));
        topNavButtons.put(route, btn);
        navTabsBar.getChildren().add(btn);
    }

    private void buildSidebar() {
        sidebar.getStyleClass().add("tibeb-sidebar");

        Label discoveryHeading = new Label("DISCOVERY");
        discoveryHeading.getStyleClass().add("tibeb-sidebar-heading");
        sidebar.getChildren().add(discoveryHeading);

        addSidebarButton(sidebar, FxRoute.HOME);
        addSidebarButton(sidebar, FxRoute.CATALOGUE);
        addSidebarButton(sidebar, FxRoute.STORY);

        Separator sep = new Separator();
        sep.setOpacity(0.22);
        sep.setPadding(new Insets(8, 0, 6, 0));

        adminSidebarSection.getChildren().add(sep);
        Label manageHeading = new Label("MANAGE");
        manageHeading.getStyleClass().add("tibeb-sidebar-heading");
        adminSidebarSection.getChildren().add(manageHeading);
        for (FxRoute r : FxRoute.values()) {
            if (r.isAdminOnly()) {
                addSidebarButton(adminSidebarSection, r);
            }
        }
        sidebar.getChildren().add(adminSidebarSection);

        Region push = new Region();
        VBox.setVgrow(push, Priority.ALWAYS);
        String dbFile = context.databaseManager().getDatabasePath().getFileName().toString();
        offlineBadgeLabel.setText("Offline SQLite\n" + dbFile);
        offlineBadgeLabel.getStyleClass().add("tibeb-sidebar-meta");
        sidebar.getChildren().addAll(push, offlineBadgeLabel);
    }

    private void addSidebarButton(VBox target, FxRoute route) {
        Button btn = new Button(route.label());
        btn.getStyleClass().setAll("tibeb-sidebar-btn");
        btn.setOnAction(e -> navigate(route));
        sidebarButtons.put(route, btn);
        target.getChildren().add(btn);
    }

    private void buildCenterAndStatusBar() {
        bannerHost.setVisible(false);
        bannerHost.setManaged(false);
        bannerHost.setPadding(new Insets(10, 22, 0, 22));
        bannerHost.setStyle("-fx-background-color: #FBF4E8;");

        VBox.setVgrow(viewContainer, Priority.ALWAYS);
        centerHost.getChildren().addAll(bannerHost, viewContainer);

        statusBar.getStyleClass().add("tibeb-statusbar");
        statusBar.setAlignment(Pos.CENTER_LEFT);
        statusBarLabel.getStyleClass().add("tibeb-statusbar-label");
        statusBar.getChildren().add(statusBarLabel);
    }

    private void buildFloatingOverlay() {
        floatingOverlay.setPickOnBounds(false);
        floatingOverlay.getChildren().add(routeHintPill);
    }

    private void registerScreens() {
        registerScreen(FxRoute.HOME, new HomeScreen(this::navigate, craftKeyword -> {
            navigate(FxRoute.CATALOGUE, false);
            catalogueSearchSink.accept(craftKeyword);
        }));
        CatalogueScreen catalogueScreen = new CatalogueScreen(
                context.catalogueService(),
                this::setStatus,
                productId -> {
                    navigate(FxRoute.STORY, false);
                    storyProductIdSink.accept(productId);
                });
        setCatalogueSearchSink(catalogueScreen::searchForKeyword);
        registerScreen(FxRoute.CATALOGUE, catalogueScreen);

        StoryAccessScreen storyAccessScreen = new StoryAccessScreen(
                context.productStoryAccessService(), this::setStatus);
        setStoryPassportSink(storyAccessScreen::lookupByPassportCode);
        setStorySkuSink(storyAccessScreen::lookupBySku);
        setStoryProductIdSink(storyAccessScreen::loadByProductId);
        registerScreen(FxRoute.STORY, storyAccessScreen);

        registerScreen(FxRoute.ARTISANS, new ArtisansScreen(
                context.artisanService(), this::setStatus, this::syncSessionUi));
        registerScreen(FxRoute.ORIGINS, new OriginsAndCategoriesScreen(
                context.craftOriginService(), context.craftCategoryService(), this::setStatus, this::syncSessionUi));
        registerScreen(FxRoute.PRODUCTS, new ProductsScreen(
                context.productService(), context.artisanService(), context.craftOriginService(),
                this::setStatus, this::syncSessionUi));
        registerScreen(FxRoute.STORIES, new ArtisanStoriesScreen(
                context.artisanStoryService(), context.artisanService(), context.productService(),
                this::setStatus, this::syncSessionUi));
        registerScreen(FxRoute.QR, new PassportsQrScreen(
                context.digitalIdentityService(), context.qrCodeService(), context.productService(),
                this::setStatus, this::syncSessionUi));
        registerScreen(FxRoute.SALES, new SalesScreen(
                context.salesService(), context.productService(), this::setStatus, this::syncSessionUi));
        registerScreen(FxRoute.ADMIN, new AdminScreen(
                context.reportService(), context.authService(), context.backupService(),
                context.databaseManager().getDatabasePath(), context.databaseManager().getBackupsDirectory(),
                this::setStatus, this::syncSessionUi, () -> changePasswordButton.fire()));
    }

    private void wireActions() {
        smartSearch.setOnOpenChanged(open -> syncHeaderModePillVisibility());
        smartSearch.setOnRouteHintChanged(decision -> {
            syncHeaderModePillVisibility();
            if (decision == null) {
                routeHintPill.setVisible(false);
                routeHintPill.setManaged(false);
            } else {
                routeHintLabel.setText("Enter opens " + decision.destination() + " · detected " + decision.kindLabel());
                routeHintPill.setVisible(true);
                routeHintPill.setManaged(true);
                positionRouteHint();
            }
        });
        smartSearch.setOnSubmit(this::handleSmartSearch);
        widthProperty().addListener((obs, o, n) -> {
            syncHeaderModePillVisibility();
            positionRouteHint();
        });

        setupAdminButton.setOnAction(e -> openFirstAdminSetup());
        registerButton.setOnAction(e -> openRegisterAccount());
        signInButton.setOnAction(e -> openSignIn());
        accountInfoButton.setOnAction(e -> openAccountInfo());
        changePasswordButton.setOnAction(e -> openChangePassword());
        visitorModeButton.setOnAction(e -> {
            context.authService().logout();
            setStatus("Signed out to Visitor Mode (Read-Only).");
            syncSessionUi();
        });
    }

    public void checkFirstRunSetupPrompt() {
        FxAsyncRunner.run(null, "Checking administrator initialization",
                () -> context.authService().hasAnyAdministrator(),
                hasAdmin -> {
                    if (disposed) {
                        return;
                    }
                    this.cachedHasAnyAdmin = hasAdmin;
                    applySessionUi(context.authService().getCurrentSession(), hasAdmin);
                    if (!hasAdmin && !firstAdminSetupInFlight && context.authService().getCurrentSession().isEmpty()) {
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
            AdminSummary admin = FxAuthDialogs.showFirstAdminSetup(window(), context.authService(), this::setStatus);
            if (admin != null) {
                this.cachedHasAnyAdmin = true;
                setStatus("Initial administrator created and signed in: " + admin.fullName());
                showBanner("Signed in as Administrator: " + admin.fullName(), FxTheme.BannerKind.SUCCESS);
            }
            syncSessionUi();
        } finally {
            firstAdminSetupInFlight = false;
            setAuthActionTriggersEnabled(true);
        }
    }

    public void openAdminLogin() {
        openSignIn();
    }

    public void openSignIn() {
        if (disposed || adminLoginCheckInFlight) {
            return;
        }
        adminLoginCheckInFlight = true;
        setAuthActionTriggersEnabled(false);
        try {
            FxAuthDialogs.SignInOutcome outcome = FxAuthDialogs.showSignIn(
                    window(), context.authService(), this::setStatus);
            if (outcome.openRegisterRequested()) {
                adminLoginCheckInFlight = false;
                setAuthActionTriggersEnabled(true);
                openRegisterAccount();
                return;
            }
            if (outcome.session() != null) {
                applyAuthenticatedSessionBanner(outcome.session());
            }
            syncSessionUi();
        } finally {
            adminLoginCheckInFlight = false;
            setAuthActionTriggersEnabled(true);
        }
    }

    public void openRegisterAccount() {
        if (disposed || adminLoginCheckInFlight) {
            return;
        }
        adminLoginCheckInFlight = true;
        setAuthActionTriggersEnabled(false);
        try {
            FxAuthDialogs.RegisterOutcome outcome = FxAuthDialogs.showRegisterAccount(
                    window(), context.authService(), this::setStatus);
            if (outcome.openSignInRequested()) {
                adminLoginCheckInFlight = false;
                setAuthActionTriggersEnabled(true);
                openSignIn();
                return;
            }
            if (outcome.session() != null) {
                applyAuthenticatedSessionBanner(outcome.session());
            }
            syncSessionUi();
        } finally {
            adminLoginCheckInFlight = false;
            setAuthActionTriggersEnabled(true);
        }
    }

    public void openAccountInfo() {
        if (disposed) {
            return;
        }
        boolean changed = FxAuthDialogs.showAccountInfo(
                window(), context.authService(), this::setStatus, this::syncSessionUi);
        if (changed) {
            if (registeredScreens.get(FxRoute.ADMIN) instanceof AdminScreen adminScreen
                    && context.authService().getCurrentAdmin().isPresent()) {
                adminScreen.loadAdmins();
            }
        }
        syncSessionUi();
    }

    private void applyAuthenticatedSessionBanner(AccountSession session) {
        if (session.isAdmin()) {
            this.cachedHasAnyAdmin = true;
            setStatus("Signed in as Administrator: " + session.fullName());
            showBanner("Signed in as Administrator: " + session.fullName(), FxTheme.BannerKind.SUCCESS);
        } else {
            setStatus("Signed in as User: " + session.fullName());
            showBanner("Signed in as User: " + session.fullName(), FxTheme.BannerKind.SUCCESS);
        }
    }

    public void openChangePassword() {
        if (disposed) {
            return;
        }
        boolean ok = FxAuthDialogs.showChangePassword(window(), context.authService(), this::setStatus, this::syncSessionUi);
        if (ok) {
            showBanner("Account password updated.", FxTheme.BannerKind.SUCCESS);
            if (registeredScreens.get(FxRoute.ADMIN) instanceof AdminScreen adminScreen
                    && context.authService().getCurrentAdmin().isPresent()) {
                adminScreen.loadAdmins();
            }
        }
        syncSessionUi();
    }

    private void setAuthActionTriggersEnabled(boolean enabled) {
        setupAdminButton.setDisable(!enabled);
        registerButton.setDisable(!enabled);
        signInButton.setDisable(!enabled);
    }

    private void handleSmartSearch(String query) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) {
            return;
        }
        if (FxSmartSearch.isDirectStoryQuery(q)) {
            navigate(FxRoute.STORY, false);
            if (q.toUpperCase().startsWith("SKU-")) {
                storySkuSink.accept(q);
            } else {
                storyPassportSink.accept(q);
            }
        } else {
            navigate(FxRoute.CATALOGUE, false);
            catalogueSearchSink.accept(q);
        }
    }

    private void positionRouteHint() {
        if (!routeHintPill.isVisible() || getScene() == null) {
            return;
        }
        Bounds searchScene = smartSearch.localToScene(smartSearch.getBoundsInLocal());
        if (searchScene == null) {
            return;
        }
        Bounds overlayPoint = floatingOverlay.sceneToLocal(searchScene);
        if (overlayPoint == null) {
            return;
        }
        double prefW = Math.max(240, routeHintPill.prefWidth(-1));
        double x = Math.max(12, Math.min(getWidth() - prefW - 12, overlayPoint.getMaxX() - prefW));
        double y = overlayPoint.getMaxY() + 6;
        routeHintPill.relocate(x, y);
    }

    public void attachAccelerators(Scene scene) {
        if (scene == null) {
            return;
        }
        scene.getAccelerators().put(
                new KeyCodeCombination(KeyCode.F, KeyCombination.CONTROL_DOWN),
                smartSearch::expand);
    }

    public void registerScreen(FxRoute route, Node node) {
        Objects.requireNonNull(route, "route");
        Objects.requireNonNull(node, "node");
        registeredScreens.put(route, node);
        if (currentRoute == route) {
            viewContainer.getChildren().setAll(node);
        }
    }

    public void setCatalogueSearchSink(Consumer<String> sink) {
        this.catalogueSearchSink = sink != null ? sink : q -> {};
    }

    public void setStoryPassportSink(Consumer<String> sink) {
        this.storyPassportSink = sink != null ? sink : p -> {};
    }

    public void setStorySkuSink(Consumer<String> sink) {
        this.storySkuSink = sink != null ? sink : s -> {};
    }

    public void setStoryProductIdSink(LongConsumer sink) {
        this.storyProductIdSink = sink != null ? sink : id -> {};
    }

    public void navigate(FxRoute route) {
        navigate(route, true);
    }

    public void navigate(FxRoute route, boolean refreshView) {
        Objects.requireNonNull(route, "route");
        boolean hasAdminSession = context.authService().getCurrentSession()
                .filter(AccountSession::isAdmin)
                .isPresent();
        if (route.isAdminOnly() && !hasAdminSession) {
            setStatus("Administrator privileges are required to open " + route.label() + ".");
            showBanner("Administrator sign-in is required for " + route.label() + ".", FxTheme.BannerKind.WARN);
            route = FxRoute.CATALOGUE;
        }
        FxRoute previous = this.currentRoute;
        this.currentRoute = route;
        if (previous != route) {
            smartSearch.reset();
        }

        // Home & Catalogue use top nav only; other screens display the #3B2218 sidebar
        boolean showSidebar = !route.isTopNavOnly();
        sidebar.setVisible(showSidebar);
        sidebar.setManaged(showSidebar);

        Node target = registeredScreens.get(route);
        if (target != null) {
            viewContainer.getChildren().setAll(target);
        }

        for (Map.Entry<FxRoute, Button> entry : topNavButtons.entrySet()) {
            entry.getValue().getStyleClass().remove("tibeb-nav-tab-active");
            if (entry.getKey() == route) {
                entry.getValue().getStyleClass().add("tibeb-nav-tab-active");
            }
        }
        for (Map.Entry<FxRoute, Button> entry : sidebarButtons.entrySet()) {
            entry.getValue().getStyleClass().remove("tibeb-sidebar-btn-active");
            if (entry.getKey() == route) {
                entry.getValue().getStyleClass().add("tibeb-sidebar-btn-active");
            }
        }

        if (refreshView && target instanceof FxView view) {
            view.refreshData();
        }
    }

    public void syncSessionUi() {
        Optional<AccountSession> current = context.authService().getCurrentSession();
        if (current.filter(AccountSession::isAdmin).isPresent()) {
            this.cachedHasAnyAdmin = true;
        }
        applySessionUi(current, this.cachedHasAnyAdmin);
        if (current.filter(AccountSession::isAdmin).isEmpty()) {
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
        FxAsyncRunner.run(null, "Refreshing administrator availability",
                () -> context.authService().hasAnyAdministrator(),
                hasAnyAdmin -> {
                    if (disposed) {
                        return;
                    }
                    Optional<AccountSession> live = context.authService().getCurrentSession();
                    boolean resolved = live.filter(AccountSession::isAdmin).isPresent() || hasAnyAdmin;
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

    private void applySessionUi(Optional<AccountSession> current, boolean hasAnyAdmin) {
        boolean isSignedIn = current.isPresent();
        boolean isAdmin = current.filter(AccountSession::isAdmin).isPresent();
        modePillLabel.getStyleClass().removeAll(
                "tibeb-mode-pill-visitor", "tibeb-mode-pill-admin", "tibeb-mode-pill-user");
        if (isAdmin) {
            AccountSession s = current.get();
            FxFonts.applyMixedText(modePillLabel, "Admin: " + s.fullName(), 11.5,
                    javafx.scene.paint.Color.web("#1F120C"), true, false, false);
            modePillLabel.getStyleClass().add("tibeb-mode-pill-admin");
        } else if (isSignedIn) {
            AccountSession s = current.get();
            FxFonts.applyMixedText(modePillLabel, "User: " + s.fullName(), 11.5,
                    javafx.scene.paint.Color.web("#FBF4E8"), true, false, false);
            modePillLabel.getStyleClass().add("tibeb-mode-pill-user");
        } else {
            FxFonts.applyMixedText(modePillLabel, "Visitor Mode", 11.5,
                    javafx.scene.paint.Color.web("#FBF4E8"), true, false, false);
            modePillLabel.getStyleClass().add("tibeb-mode-pill-visitor");
        }

        if (isSignedIn) {
            changePasswordButton.setText(current.get().hasLocalPassword() ? "Password" : "Set Password");
        }

        setControlVisible(setupAdminButton, !isSignedIn && !hasAnyAdmin);
        setControlVisible(registerButton, !isSignedIn);
        setControlVisible(signInButton, !isSignedIn);
        setControlVisible(accountInfoButton, isSignedIn);
        setControlVisible(changePasswordButton, isSignedIn);
        setControlVisible(visitorModeButton, isSignedIn);
        setControlVisible(adminTopMenu, isAdmin);
        setControlVisible(adminSidebarSection, isAdmin);

        if (!isAdmin && currentRoute.isAdminOnly()) {
            navigate(FxRoute.CATALOGUE);
        }
    }

    private static void setControlVisible(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    public void showBanner(String message, FxTheme.BannerKind kind) {
        HBox bar = FxTheme.feedbackBanner(message, kind, this::clearBanner);
        HBox.setHgrow(bar, Priority.ALWAYS);
        bannerHost.getChildren().setAll(bar);
        bannerHost.setVisible(true);
        bannerHost.setManaged(true);
    }

    public void clearBanner() {
        bannerHost.getChildren().clear();
        bannerHost.setVisible(false);
        bannerHost.setManaged(false);
    }

    public void setStatus(String message) {
        if (message != null && !message.isBlank()) {
            statusBarLabel.setText(message);
        }
    }

    public FxRoute currentRoute() {
        return currentRoute;
    }

    public FxSmartSearch smartSearch() {
        return smartSearch;
    }

    public Window window() {
        return getScene() != null ? getScene().getWindow() : null;
    }

    public void dispose() {
        this.disposed = true;
    }
}
