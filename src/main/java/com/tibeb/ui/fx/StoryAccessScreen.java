package com.tibeb.ui.fx;

import com.tibeb.domain.Artisan;
import com.tibeb.domain.ArtisanStory;
import com.tibeb.domain.CraftCategory;
import com.tibeb.domain.CraftOrigin;
import com.tibeb.domain.DigitalIdentity;
import com.tibeb.domain.IdentityStatus;
import com.tibeb.domain.Product;
import com.tibeb.domain.ProductPassportView;
import com.tibeb.domain.ProductStatus;
import com.tibeb.service.MediaAssetRecord;
import com.tibeb.service.MediaCatalogService;
import com.tibeb.service.ProductStoryAccessService;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Step 4: Functionality #7 Visitor & Admin Product Story Access and Passport Lookup in JavaFX 24.
 * Matches Story access.png left vector craft panel + Story access (visitor).png populated layout
 * while preserving every Product, Artisan, Origin, Category, and Story field from ProductStoryPanel.
 */
public final class StoryAccessScreen extends BorderPane implements FxView {

    private static final String DEFAULT_BANNER =
            "Enter a Passport Code (TIBEB-YYYY-NNNNNN), Product SKU (SKU-YYYY-NNNN), or open a product from Catalogue.";

    private final ProductStoryAccessService storyAccessService;
    private final Consumer<String> statusSink;

    final TextField passportCodeField = new TextField();
    final TextField productSkuField = new TextField();
    final Button lookupPassportButton = FxTheme.primaryButton("Look up Passport");
    final Button lookupSkuButton = FxTheme.goldButton("Look up SKU");
    final Button clearButton = FxTheme.secondaryButton("Clear");

    // Left dark vector & heritage visual panel
    final VBox artPanel = new VBox(10);
    final StackPane artCanvasHost = new StackPane();
    final Label artPassportLabel = new Label("Passport Verification");
    final Label artCaptionLabel = new Label("Awaiting offline passport or SKU lookup");
    final Label artCreditLabel = new Label();
    final FlowPane artBadgeRow = new FlowPane(6, 4);
    final Button watchFilmButton = new Button("Watch Heritage Film");
    final Button nextPhotoButton = new Button("Next Photo");

    // Right detail card
    final VBox statusBannerHost = new VBox();
    final VBox detailContent = new VBox(14);
    final ScrollPane detailScroll = new ScrollPane(detailContent);

    private Optional<ProductPassportView> lastResult = Optional.empty();
    private long lookupGeneration;

    public StoryAccessScreen(ProductStoryAccessService storyAccessService, Consumer<String> statusSink) {
        this.storyAccessService = Objects.requireNonNull(storyAccessService, "storyAccessService");
        this.statusSink = statusSink;

        getStyleClass().add("tibeb-page");
        setMinSize(0, 0);

        HBox header = FxTheme.screenHeader(
                "ታሪክ ፍለጋ",
                "Product Story Access",
                "Functionality #7 — Offline digital passport verification, artisan heritage, cultural origin, and narratives",
                null);

        // Lookup bar using FlowPane for buttons
        passportCodeField.setPromptText("TIBEB-YYYY-NNNNNN");
        passportCodeField.setPrefWidth(190);
        FxFonts.installEthiopicInputSupport(passportCodeField);
        productSkuField.setPromptText("SKU-YYYY-NNNN");
        productSkuField.setPrefWidth(165);
        FxFonts.installEthiopicInputSupport(productSkuField);

        Label passportLbl = new Label("Passport code:");
        passportLbl.setStyle("-fx-font-weight: bold;");
        Label skuLbl = new Label("Product SKU:");
        skuLbl.setStyle("-fx-font-weight: bold;");

        FlowPane lookupControls = FxTheme.buttonRow(
                passportLbl, passportCodeField, lookupPassportButton,
                skuLbl, productSkuField, lookupSkuButton,
                clearButton);
        VBox lookupCard = FxTheme.card("Passport & SKU Lookup", lookupControls);

        VBox topSection = new VBox(12, header, lookupCard);
        BorderPane.setMargin(topSection, new Insets(0, 0, 12, 0));
        setTop(topSection);

        // Two-column split: left dark craft card + right story passport document
        buildLeftArtPanel();
        buildRightDetailCard();

        HBox mainSplit = new HBox(16, artPanel, rightCardWrapper());
        mainSplit.setMinSize(0, 0);
        VBox.setVgrow(mainSplit, Priority.ALWAYS);
        setCenter(mainSplit);

        wireEvents();
        renderAwaitingState();
    }

    private void buildLeftArtPanel() {
        artPanel.getStyleClass().add("tibeb-story-art-panel");
        artPanel.setMinWidth(245);
        artPanel.setPrefWidth(272);
        artPanel.setMaxWidth(295);
        artPanel.setMinHeight(0);
        artPanel.setAlignment(Pos.TOP_CENTER);

        artCanvasHost.setPadding(new Insets(12, 14, 4, 14));
        artCanvasHost.setMinSize(224, 148);
        artCanvasHost.setPrefSize(236, 154);
        artCanvasHost.setMaxSize(256, 168);
        artCanvasHost.setAlignment(Pos.CENTER);

        VBox meta = new VBox(6);
        meta.setPadding(new Insets(0, 14, 12, 14));
        meta.setAlignment(Pos.CENTER_LEFT);
        artPassportLabel.getStyleClass().add("tibeb-story-art-code");
        artPassportLabel.setWrapText(true);
        artCaptionLabel.getStyleClass().add("tibeb-story-art-caption");
        artCaptionLabel.setWrapText(true);
        artCreditLabel.getStyleClass().add("tibeb-home-showcase-caption");
        artCreditLabel.setWrapText(true);
        artBadgeRow.setAlignment(Pos.CENTER_LEFT);

        watchFilmButton.getStyleClass().add("tibeb-btn-hero-outline");
        nextPhotoButton.getStyleClass().add("tibeb-btn-hero-outline");
        FlowPane mediaButtons = FxTheme.buttonRow(nextPhotoButton, watchFilmButton);

        meta.getChildren().addAll(artPassportLabel, artCaptionLabel, artCreditLabel, artBadgeRow, mediaButtons);

        Region push = new Region();
        VBox.setVgrow(push, Priority.ALWAYS);

        artPanel.getChildren().addAll(
                TibebVectorArt.tibebBorder(8),
                artCanvasHost,
                push,
                meta,
                TibebVectorArt.tibebBorder(8));
    }

    private VBox rightCardWrapper() {
        VBox wrapper = new VBox(10);
        wrapper.getStyleClass().add("tibeb-card");
        wrapper.setMinSize(0, 0);
        HBox.setHgrow(wrapper, Priority.ALWAYS);

        Label cardHeader = new Label("Craft Passport & Heritage Narrative");
        cardHeader.getStyleClass().add("tibeb-card-header");
        cardHeader.setMaxWidth(Double.MAX_VALUE);

        detailContent.setPadding(new Insets(6, 4, 8, 2));
        detailScroll.setFitToWidth(true);
        detailScroll.setMinHeight(0);
        detailScroll.getStyleClass().add("tibeb-scroll-light");
        detailScroll.setStyle("-fx-background-color: transparent; -fx-border-color: transparent;");
        VBox.setVgrow(detailScroll, Priority.ALWAYS);

        wrapper.getChildren().addAll(cardHeader, statusBannerHost, detailScroll);
        return wrapper;
    }

    private void buildRightDetailCard() {
        detailContent.setFillWidth(true);
    }

    private void wireEvents() {
        lookupPassportButton.setOnAction(e -> lookupByPassportCode(passportCodeField.getText()));
        passportCodeField.setOnAction(e -> lookupByPassportCode(passportCodeField.getText()));
        lookupSkuButton.setOnAction(e -> lookupBySku(productSkuField.getText()));
        productSkuField.setOnAction(e -> lookupBySku(productSkuField.getText()));
        clearButton.setOnAction(e -> resetView());
        watchFilmButton.setOnAction(e -> FxMediaSupport.openCraftVideoDialog(
                FxAdminUi.windowOf(this),
                MediaCatalogService.bundled(),
                lastResult.map(v -> v.craftCategory().getName()).orElse(null)));
        nextPhotoButton.setOnAction(e -> {
            FxMediaSupport.advanceRotationEpoch();
            if (lastResult.isPresent()) {
                renderResult(lastResult);
            } else {
                refreshAwaitingVisual();
            }
        });
    }

    @Override
    public void refreshData() {
        String code = passportCodeField.getText();
        String sku = productSkuField.getText();
        if (code != null && !code.isBlank()) {
            lookupByPassportCode(code);
        } else if (sku != null && !sku.isBlank()) {
            lookupBySku(sku);
        }
    }

    public void loadByProductId(long productId) {
        long gen = ++lookupGeneration;
        FxAsyncRunner.run(this, "Loading product story",
                () -> storyAccessService.findByProductId(productId),
                opt -> {
                    if (gen == lookupGeneration) {
                        renderResult(opt);
                    }
                },
                statusSink,
                null);
    }

    public void lookupByPassportCode(String code) {
        long gen = ++lookupGeneration;
        FxAsyncRunner.run(this, "Looking up passport code",
                () -> storyAccessService.findByPassportCode(code),
                opt -> {
                    if (gen == lookupGeneration) {
                        renderResult(opt);
                    }
                },
                statusSink,
                null);
    }

    public void lookupBySku(String sku) {
        long gen = ++lookupGeneration;
        FxAsyncRunner.run(this, "Looking up product SKU",
                () -> storyAccessService.findByProductSku(sku),
                opt -> {
                    if (gen == lookupGeneration) {
                        renderResult(opt);
                    }
                },
                statusSink,
                null);
    }

    public void resetView() {
        lookupGeneration++;
        passportCodeField.clear();
        productSkuField.clear();
        renderAwaitingState();
    }

    private void renderAwaitingState() {
        this.lastResult = Optional.empty();
        setBanner(DEFAULT_BANNER, FxTheme.BannerKind.INFO);
        refreshAwaitingVisual();
        FxFonts.applyMixedText(artPassportLabel, "TIBEB Digital Passport", 13.0,
                javafx.scene.paint.Color.web("#E0A12E"), true, false, true);
        FxFonts.applyMixedText(artCaptionLabel,
                "Enter a Passport code or SKU above to inspect craft origin and artisan stories.", 11.5,
                javafx.scene.paint.Color.web("#F6EBD7"), false, false, true);
        artBadgeRow.getChildren().setAll(FxTheme.statusBadge("READY"));
        watchFilmButton.setText("Watch Heritage Film");

        detailContent.getChildren().setAll(emptyHintBox(
                "Verify a craft story offline",
                "Look up by Passport code (TIBEB-YYYY-NNNNNN), look up by Product SKU (SKU-YYYY-NNNN), or click Read story on any Catalogue item.",
                false));
    }

    private void renderResult(Optional<ProductPassportView> optView) {
        this.lastResult = optView;
        if (optView.isEmpty()) {
            setBanner("No matching product or digital passport was found for the entered code or SKU.", FxTheme.BannerKind.WARN);
            artCanvasHost.getChildren().setAll(TibebVectorArt.jebenaPot(176, 146, true));
            FxFonts.applyMixedText(artPassportLabel, "No passport found", 13.0,
                    javafx.scene.paint.Color.web("#E0A12E"), true, false, true);
            FxFonts.applyMixedText(artCaptionLabel,
                    "Verify the Passport code (TIBEB-YYYY-NNNNNN) or SKU (SKU-YYYY-NNNN).", 11.5,
                    javafx.scene.paint.Color.web("#F6EBD7"), false, false, true);
            artCreditLabel.setText("");
            artBadgeRow.getChildren().setAll(FxTheme.statusBadge("NOT FOUND"));

            detailContent.getChildren().setAll(emptyHintBox(
                    "No passport found",
                    "Please verify the Passport Code (for example TIBEB-2026-000001) or Product SKU (for example SKU-2026-0001), or browse in Catalogue.",
                    true));
            return;
        }

        ProductPassportView v = optView.get();
        Product p = v.product();
        Artisan a = v.artisan();
        CraftOrigin o = v.craftOrigin();
        CraftCategory c = v.craftCategory();
        DigitalIdentity di = v.digitalIdentity();

        productSkuField.setText(p.getProductSku());
        passportCodeField.setText(di != null ? di.getPassportCode() : "");

        boolean revoked = di != null && di.getStatus() == IdentityStatus.REVOKED;
        boolean unavailable = p.getStatus() == ProductStatus.ARCHIVED || p.getStatus() == ProductStatus.UNAVAILABLE;

        if (revoked) {
            setBanner("PASSPORT REVOKED (" + di.getPassportCode()
                    + ") — Digital identity is revoked; historical craft record shown below.", FxTheme.BannerKind.DANGER);
        } else if (unavailable) {
            setBanner("Product Status: " + p.getStatus().name()
                    + (di != null ? " | Passport: " + di.getPassportCode() + " (" + di.getStatus().name() + ")"
                    : " | No Digital Passport Issued"), FxTheme.BannerKind.WARN);
        } else {
            setBanner("Passport active — " + p.getName()
                    + (di != null ? " | Verified Passport: " + di.getPassportCode() : " | Passport Pending Issuance"),
                    FxTheme.BannerKind.SUCCESS);
        }

        // Update left heritage visual + vector fallback card
        int epoch = FxMediaSupport.currentRotationEpoch();
        MediaCatalogService mediaCatalog = MediaCatalogService.bundled();
        Optional<MediaAssetRecord> craftPhoto = mediaCatalog.selectCraftMedia(
                c.getName(), p.getName(), p.getMaterials() + " " + o.getOriginName(),
                "story:" + p.getProductSku(), epoch);
        FxMediaSupport.loadCraftMedia(artCanvasHost, craftPhoto, c.getName(), 228, 148, false,
                craftPhoto.isPresent() ? "Illustrative Craft Ref." : null,
                applied -> artCreditLabel.setText(applied != null ? applied.attribution() : ""));
        FxFonts.applyMixedText(artPassportLabel, di != null ? di.getPassportCode() : "Passport Pending",
                13.0, javafx.scene.paint.Color.web("#E0A12E"), true, false, true);
        FxFonts.applyMixedText(artCaptionLabel,
                p.getProductSku() + " · " + c.getName() + " from " + o.getOriginName(),
                11.5, javafx.scene.paint.Color.web("#F6EBD7"), false, false, true);
        artBadgeRow.getChildren().setAll(
                FxTheme.statusBadge(p.getStatus().name()),
                FxTheme.statusBadge(di != null ? di.getStatus().name() : "UNISSUED"));
        Optional<MediaAssetRecord> matchedFilm = mediaCatalog.selectVideoForCategory(c.getName());
        boolean hasDedicatedCraftFilm = matchedFilm.isPresent()
                && !"video-heritage-background".equals(matchedFilm.get().id());
        watchFilmButton.setText(hasDedicatedCraftFilm
                ? "Watch " + c.getName() + " Film"
                : "Watch Heritage Film");

        // Populate complete structured narrative sections on right
        detailContent.getChildren().clear();

        // 1. Product summary
        Label productTitle = new Label();
        productTitle.getStyleClass().add("tibeb-title");
        productTitle.setWrapText(true);
        FxFonts.applyMixedText(productTitle, p.getName(), 26.0, javafx.scene.paint.Color.web("#1F120C"), true, true, true);

        FlowPane productMeta = new FlowPane(10, 6);
        productMeta.getChildren().addAll(
                metaChip("SKU", p.getProductSku()),
                metaChip("Price", p.getUnitPrice().toEtbFormatted()),
                FxTheme.statusBadge(p.getStatus().name()));
        if (di != null) {
            productMeta.getChildren().add(metaChip("Passport", di.getPassportCode()));
            productMeta.getChildren().add(FxTheme.statusBadge(di.getStatus().name()));
        }

        Label materialsLbl = bodyLabel("Materials: " + p.getMaterials(), true, 13.0, "#1F120C");
        detailContent.getChildren().addAll(productTitle, productMeta, materialsLbl);

        if (!p.getDescription().isBlank()) {
            detailContent.getChildren().add(bodyLabel(p.getDescription(), false, 13.0, "#3B2218"));
        }

        // 2. The maker's story (ArtisanStories)
        VBox storiesSection = sectionBox("The maker's story (" + v.stories().size() + ")");
        if (v.stories().isEmpty()) {
            Label noStory = bodyLabel(
                    "No custom story records attached yet; origin cultural background applies as passport summary.",
                    false, 12.5, "#6B574A");
            noStory.getStyleClass().add("tibeb-subtitle");
            storiesSection.getChildren().add(noStory);
        } else {
            for (ArtisanStory st : v.stories()) {
                String scope = st.getProductId() != null ? "Product-Specific Story" : "Artisan Heritage Story";
                VBox storyCard = new VBox(4);
                storyCard.getStyleClass().add("tibeb-story-narrative-card");
                Label stTitle = bodyLabel(st.getTitle(), true, 14.0, "#1F120C");
                Label stScope = bodyLabel(st.getStoryType().name() + " · " + scope, false, 12.5, "#6B574A");
                stScope.getStyleClass().add("tibeb-subtitle");
                Label stBody = bodyLabel(st.getNarrative(), false, 13.0, "#3B2218");
                storyCard.getChildren().addAll(stTitle, stScope, stBody);
                storiesSection.getChildren().add(storyCard);
            }
        }
        detailContent.getChildren().add(storiesSection);

        // 3. Artisan profile
        VBox artisanSection = sectionBox("Artisan Profile");
        String location = a.getTownOrCommunity().isBlank()
                ? a.getRegion()
                : a.getTownOrCommunity() + ", " + a.getRegion();
        VBox artisanTextCol = new VBox(6);
        HBox.setHgrow(artisanTextCol, Priority.ALWAYS);
        Label artisanName = bodyLabel(a.getFullName() + " (" + a.getArtisanCode() + ")", true, 14.0, "#1F120C");
        Label artisanMeta = bodyLabel("Location: " + location + "  |  Specialty: "
                + a.getCraftSpecialty() + " (" + a.getYearsExperience() + " yrs)", false, 13.0, "#3B2218");
        artisanTextCol.getChildren().addAll(artisanName, artisanMeta);

        if (!a.getBackgroundBio().isBlank()) {
            artisanTextCol.getChildren().add(bodyLabel("Biography: " + a.getBackgroundBio(), false, 13.0, "#3B2218"));
        }
        if (!a.getContactInfo().isBlank()) {
            Label contact = bodyLabel("Contact Info: " + a.getContactInfo(), false, 12.5, "#6B574A");
            contact.getStyleClass().add("tibeb-subtitle");
            artisanTextCol.getChildren().add(contact);
        }
        VBox artisanVisual = FxMediaSupport.buildContextMediaPanel("Craft Practice Reference", 204, 114);
        FxMediaSupport.updateContextMediaPanel(
                artisanVisual,
                mediaCatalog.selectArtisanMedia(a.getCraftSpecialty(), a.getRegion(), "art:" + a.getArtisanCode(), epoch),
                a.getCraftSpecialty(),
                "Illustrative Craft",
                "Artisan emblem placeholder (no individual artisan photo stored)");
        HBox artisanSplit = new HBox(12, artisanTextCol, artisanVisual);
        artisanSplit.setAlignment(Pos.TOP_LEFT);
        artisanSection.getChildren().add(artisanSplit);
        detailContent.getChildren().add(artisanSection);

        // 4. Craft Origin & Cultural Heritage
        VBox originSection = sectionBox("Craft Origin & Cultural Heritage");
        VBox originTextCol = new VBox(6);
        HBox.setHgrow(originTextCol, Priority.ALWAYS);
        Label originLine = bodyLabel("Category: " + c.getName() + "  |  Origin: "
                + o.getOriginName() + " (" + o.getRegion() + ")", true, 13.0, "#1F120C");
        originTextCol.getChildren().add(originLine);

        if (!o.getCulturalBackground().isBlank()) {
            originTextCol.getChildren().add(bodyLabel("Cultural Background: " + o.getCulturalBackground(), false, 13.0, "#3B2218"));
        }
        if (!o.getTraditionalTechniques().isBlank()) {
            originTextCol.getChildren().add(bodyLabel("Traditional Techniques: " + o.getTraditionalTechniques(), false, 13.0, "#3B2218"));
        }
        VBox originVisual = FxMediaSupport.buildContextMediaPanel("Regional Origin Heritage", 204, 114);
        FxMediaSupport.updateContextMediaPanel(
                originVisual,
                mediaCatalog.selectOriginMedia(o.getOriginName(), o.getRegion(), "org:" + o.getId(), epoch),
                c.getName(),
                "Origin Ref.",
                "Regional craft emblem (no specific site photograph matched)");
        HBox originSplit = new HBox(12, originTextCol, originVisual);
        originSplit.setAlignment(Pos.TOP_LEFT);
        originSection.getChildren().add(originSplit);
        detailContent.getChildren().add(originSection);
    }

    private void refreshAwaitingVisual() {
        Optional<MediaAssetRecord> spotlight = MediaCatalogService.bundled()
                .selectSpotlight("story-await", FxMediaSupport.currentRotationEpoch());
        FxMediaSupport.loadCraftMedia(artCanvasHost, spotlight, "Traditional Weaving", 228, 148, false,
                spotlight.isPresent() ? "Heritage Visual" : null,
                applied -> artCreditLabel.setText(applied != null ? applied.attribution() : ""));
    }

    private static Label bodyLabel(String text, boolean bold, double size, String colorHex) {
        Label lbl = new Label();
        lbl.getStyleClass().add("tibeb-body-text");
        lbl.setWrapText(true);
        lbl.setStyle("-fx-text-fill: " + colorHex + ";"
                + (bold ? " -fx-font-weight: bold;" : "")
                + " -fx-font-size: " + size + "px;");
        FxFonts.applyMixedText(lbl, text, size, javafx.scene.paint.Color.web(colorHex), bold, false, true);
        return lbl;
    }

    private void setBanner(String message, FxTheme.BannerKind kind) {
        statusBannerHost.getChildren().setAll(FxTheme.feedbackBanner(message, kind, null));
    }

    private VBox emptyHintBox(String heading, String copy, boolean useJebena) {
        VBox box = new VBox(8);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(18));
        Label h = new Label(heading);
        h.getStyleClass().add("tibeb-section-title");
        Label c = new Label(copy);
        c.getStyleClass().add("tibeb-subtitle");
        c.setWrapText(true);
        c.setMaxWidth(480);
        box.getChildren().addAll(
                useJebena ? TibebVectorArt.jebenaPot(84, 76, true) : TibebVectorArt.mesobBasket(84, 76, true),
                h,
                c);
        return box;
    }

    private static VBox sectionBox(String title) {
        VBox box = new VBox(6);
        box.getStyleClass().add("tibeb-story-section-divider");
        Label heading = new Label(title);
        heading.getStyleClass().add("tibeb-section-title");
        box.getChildren().add(heading);
        return box;
    }

    private static HBox metaChip(String key, String value) {
        Label k = new Label(key + ":");
        k.getStyleClass().add("tibeb-subtitle");
        Label v = new Label();
        v.setStyle("-fx-font-weight: bold; -fx-text-fill: #1F120C;");
        FxFonts.applyMixedText(v, value == null ? "" : value, 13.0,
                javafx.scene.paint.Color.web("#1F120C"), true, false, false);
        HBox chip = new HBox(4, k, v);
        chip.setAlignment(Pos.CENTER_LEFT);
        chip.setStyle("-fx-background-color: #F6EBD7; -fx-padding: 3px 8px; -fx-background-radius: 3px;");
        return chip;
    }
}
