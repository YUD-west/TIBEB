package com.tibeb.ui.fx;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * Step 2: JavaFX Home / Landing screen matching Home.png with vector Ethiopian craft art
 * (mesob basket and clay jebena), no video playback, dual primary CTAs, and 4 craft links.
 */
public final class HomeScreen extends BorderPane implements FxView {

    final Button exploreButton = FxTheme.primaryButton("Explore collection");
    final Button verifyStoryButton = new Button("Verify a story");
    final FlowPane heroCtaRow;
    final FlowPane craftLinksRow = new FlowPane(12, 8);

    private final Consumer<FxRoute> onNavigate;
    private final Consumer<String> onExploreCraft;

    public HomeScreen(Consumer<FxRoute> onNavigate, Consumer<String> onExploreCraft) {
        this.onNavigate = Objects.requireNonNull(onNavigate, "onNavigate");
        this.onExploreCraft = Objects.requireNonNull(onExploreCraft, "onExploreCraft");

        getStyleClass().add("tibeb-hero");
        setMinSize(0, 0);

        // Striped coffee woven backdrop + responsive two-column hero
        StackPane heroArea = new StackPane();
        heroArea.getStyleClass().add("tibeb-hero");
        heroArea.setMinSize(0, 0);
        VBox.setVgrow(heroArea, Priority.ALWAYS);

        Pane backdropHost = new Pane();
        backdropHost.setMinSize(0, 0);
        Canvas backdropCanvas = new Canvas(600, 320);
        backdropHost.getChildren().add(backdropCanvas);
        backdropCanvas.widthProperty().bind(backdropHost.widthProperty());
        backdropCanvas.heightProperty().bind(backdropHost.heightProperty());
        backdropHost.widthProperty().addListener((o, ov, nv) ->
                TibebVectorArt.paintHeroWovenBackdrop(backdropCanvas, nv.doubleValue(), backdropHost.getHeight()));
        backdropHost.heightProperty().addListener((o, ov, nv) ->
                TibebVectorArt.paintHeroWovenBackdrop(backdropCanvas, backdropHost.getWidth(), nv.doubleValue()));

        HBox heroColumns = new HBox(24);
        heroColumns.setAlignment(Pos.CENTER_LEFT);
        heroColumns.setPadding(new Insets(18, 38, 18, 38));
        heroColumns.setMinSize(0, 0);

        // Left copy column
        VBox copyColumn = new VBox(11);
        copyColumn.setAlignment(Pos.CENTER_LEFT);
        copyColumn.setMinWidth(380);
        copyColumn.setPrefWidth(540);
        HBox.setHgrow(copyColumn, Priority.ALWAYS);

        Label eyebrow = new Label("የእጅ ጥበብ ታሪክ");
        eyebrow.getStyleClass().add("tibeb-hero-eyebrow");

        Text line1 = new Text("Every thread\nremembers ");
        line1.getStyleClass().add("tibeb-hero-title");
        Text accent = new Text("its maker.");
        accent.getStyleClass().add("tibeb-hero-title-gold");
        TextFlow headline = new TextFlow(line1, accent);
        headline.setLineSpacing(2);

        Label subtitle = new Label(
                "Ethiopian artisan identity, craft origins, and verifiable product stories preserved locally in offline storage.");
        subtitle.getStyleClass().add("tibeb-hero-subtitle");
        subtitle.setWrapText(true);
        subtitle.setMaxWidth(490);

        verifyStoryButton.getStyleClass().add("tibeb-btn-hero-outline");
        exploreButton.setOnAction(e -> this.onNavigate.accept(FxRoute.CATALOGUE));
        verifyStoryButton.setOnAction(e -> this.onNavigate.accept(FxRoute.STORY));
        heroCtaRow = FxTheme.buttonRow(exploreButton, verifyStoryButton);

        Label searchHint = new Label("Press Ctrl+F anytime to look up a keyword, Passport code (TIBEB-YYYY-NNNNNN), or SKU.");
        searchHint.getStyleClass().add("tibeb-hero-shortcut-hint");
        searchHint.setWrapText(true);

        copyColumn.getChildren().addAll(eyebrow, headline, subtitle, heroCtaRow, searchHint);

        // Right vector craft art column (mesob + jebena, pure Canvas)
        StackPane artPane = new StackPane();
        artPane.setAlignment(Pos.CENTER);
        artPane.setMinSize(220, 190);
        artPane.setPrefSize(400, 320);
        Canvas artCanvas = new Canvas(340, 290);
        artPane.getChildren().add(artCanvas);
        artPane.widthProperty().addListener((o, ov, nv) -> redrawArt(artCanvas, artPane));
        artPane.heightProperty().addListener((o, ov, nv) -> redrawArt(artCanvas, artPane));
        TibebVectorArt.paintHeroCraftTableau(artCanvas, 340, 290);
        HBox.setHgrow(artPane, Priority.SOMETIMES);

        heroColumns.getChildren().addAll(copyColumn, artPane);
        heroArea.getChildren().addAll(backdropHost, heroColumns);
        setCenter(heroArea);

        // Bottom 4-craft strip + closing diamond Tibeb border
        VBox footerStrip = new VBox(0);
        HBox craftStripBox = new HBox(16);
        craftStripBox.getStyleClass().add("tibeb-craft-strip");
        craftStripBox.setAlignment(Pos.CENTER_LEFT);

        Label stripCaption = new Label("Browse heritage crafts:");
        stripCaption.getStyleClass().add("tibeb-subtitle");
        stripCaption.setMinWidth(Region.USE_PREF_SIZE);

        craftLinksRow.setAlignment(Pos.CENTER_LEFT);
        addCraftLink("ሽመና", "Weaving");
        addCraftLink("ሰፌት", "Basketry");
        addCraftLink("ሸክላ", "Pottery");
        addCraftLink("ቅርጻ ቅርጽ", "Wood carving");
        HBox.setHgrow(craftLinksRow, Priority.ALWAYS);

        craftStripBox.getChildren().addAll(stripCaption, craftLinksRow);
        footerStrip.getChildren().addAll(craftStripBox, TibebVectorArt.tibebBorder(18));
        setBottom(footerStrip);
    }

    private static void redrawArt(Canvas canvas, Pane container) {
        double w = Math.max(200, Math.min(460, container.getWidth()));
        double h = Math.max(190, Math.min(380, container.getHeight()));
        canvas.setWidth(w);
        canvas.setHeight(h);
        TibebVectorArt.paintHeroCraftTableau(canvas, w, h);
    }

    private void addCraftLink(String geez, String english) {
        Label geezLbl = new Label(geez);
        geezLbl.getStyleClass().add("tibeb-craft-geez");
        Label engLbl = new Label(english);
        HBox graphic = new HBox(6, geezLbl, engLbl);
        graphic.setAlignment(Pos.CENTER);

        Button btn = new Button();
        btn.setGraphic(graphic);
        btn.getStyleClass().add("tibeb-craft-link");
        btn.setAccessibleText(geez + " " + english);
        btn.setOnAction(e -> onExploreCraft.accept(english));
        craftLinksRow.getChildren().add(btn);
    }

    @Override
    public void refreshData() {
        // Home uses offline vector craft artwork and live header search without blocking queries.
    }
}
