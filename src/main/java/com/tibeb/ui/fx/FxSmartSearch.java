package com.tibeb.ui.fx;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.shape.SVGPath;

import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Collapsible header smart search pill with live passport / SKU / keyword routing hints.
 */
public final class FxSmartSearch extends HBox {

    private static final Pattern PASSPORT = Pattern.compile("^TIBEB-\\d{4}-\\d{6}$", Pattern.CASE_INSENSITIVE);
    private static final Pattern SKU = Pattern.compile("^SKU-\\d{4}-\\d{4}$", Pattern.CASE_INSENSITIVE);

    public record RouteDecision(String destination, String kindLabel) {
    }

    private final Button iconButton = new Button();
    private final TextField field = new TextField();
    private boolean open;
    private double expandedWidth = 210.0;
    private Consumer<RouteDecision> onRouteHintChanged = d -> {};
    private Consumer<Boolean> onOpenChanged = o -> {};
    private Consumer<String> onSubmit = q -> {};

    public FxSmartSearch() {
        getStyleClass().add("tibeb-search-box");
        setAlignment(Pos.CENTER_LEFT);
        setSpacing(4);
        setMinHeight(30);
        setPrefHeight(30);
        setMaxHeight(30);

        SVGPath magnifier = new SVGPath();
        magnifier.setContent("M11 2a9 9 0 1 0 5.6 16l4.2 4.2 1.4-1.4-4.2-4.2A9 9 0 0 0 11 2zm0 2a7 7 0 1 1 0 14 7 7 0 0 1 0-14z");
        magnifier.setScaleX(0.65);
        magnifier.setScaleY(0.65);
        magnifier.setStyle("-fx-fill: #F6EBD7;");

        iconButton.setGraphic(magnifier);
        iconButton.getStyleClass().add("tibeb-btn-quiet");
        iconButton.setMinSize(22, 26);
        iconButton.setPrefSize(22, 26);
        iconButton.setMaxSize(22, 26);
        iconButton.setPadding(new Insets(0));
        iconButton.setFocusTraversable(false);
        iconButton.setOnAction(e -> {
            if (open && field.getText().isBlank()) {
                collapse();
            } else {
                expand();
            }
        });

        field.getStyleClass().add("tibeb-search-field");
        field.setPromptText("Keyword, passport, or SKU");
        field.setAccessibleText("Search by keyword, passport code or SKU");
        HBox.setHgrow(field, Priority.ALWAYS);

        field.textProperty().addListener((obs, oldV, newV) -> {
            if (!open && newV != null && !newV.isEmpty()) {
                open = true;
                syncLayout();
            }
            onRouteHintChanged.accept(classify(newV));
        });

        field.setOnAction(e -> submitCurrent());
        field.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                reset();
                e.consume();
            }
        });
        field.focusedProperty().addListener((obs, oldV, focused) -> {
            if (focused) {
                if (!getStyleClass().contains("tibeb-search-box-focused")) {
                    getStyleClass().add("tibeb-search-box-focused");
                }
            } else {
                getStyleClass().remove("tibeb-search-box-focused");
                if (field.getText() == null || field.getText().isEmpty()) {
                    collapse();
                }
            }
        });

        getChildren().addAll(iconButton, field);
        syncLayout();
    }

    public static RouteDecision classify(String value) {
        String s = value == null ? "" : value.trim();
        if (s.isEmpty()) {
            return null;
        }
        if (PASSPORT.matcher(s).matches()) {
            return new RouteDecision("#7 Product Story Access", "passport code");
        }
        if (SKU.matcher(s).matches()) {
            return new RouteDecision("#7 Product Story Access", "SKU");
        }
        return new RouteDecision("#8 Product Catalogue & Search", "keyword");
    }

    public static boolean isDirectStoryQuery(String value) {
        String s = value == null ? "" : value.trim();
        return PASSPORT.matcher(s).matches() || SKU.matcher(s).matches();
    }

    public void setExpandedWidth(double expandedWidth) {
        this.expandedWidth = Math.max(150.0, expandedWidth);
        syncLayout();
    }

    public void setOnRouteHintChanged(Consumer<RouteDecision> listener) {
        this.onRouteHintChanged = listener != null ? listener : d -> {};
    }

    public void setOnOpenChanged(Consumer<Boolean> listener) {
        this.onOpenChanged = listener != null ? listener : o -> {};
    }

    public void setOnSubmit(Consumer<String> listener) {
        this.onSubmit = listener != null ? listener : q -> {};
    }

    public boolean isOpen() {
        return open;
    }

    public TextField field() {
        return field;
    }

    public void expand() {
        open = true;
        syncLayout();
        field.requestFocus();
    }

    public void collapse() {
        open = false;
        syncLayout();
        onRouteHintChanged.accept(null);
    }

    public void reset() {
        open = false;
        if (!field.getText().isEmpty()) {
            field.clear();
        }
        syncLayout();
        onRouteHintChanged.accept(null);
    }

    public void submitCurrent() {
        String q = field.getText() == null ? "" : field.getText().trim();
        if (!q.isEmpty()) {
            reset();
            onSubmit.accept(q);
        }
    }

    private void syncLayout() {
        field.setVisible(open);
        field.setManaged(open);
        double w = open ? expandedWidth : 34.0;
        setMinWidth(w);
        setPrefWidth(w);
        setMaxWidth(w);
        onOpenChanged.accept(open);
    }

    public static HBox createRouteHintPill(Label label) {
        label.getStyleClass().add("tibeb-route-hint-label");
        HBox box = new HBox(label);
        box.getStyleClass().add("tibeb-route-hint");
        box.setVisible(false);
        box.setManaged(false);
        box.setMouseTransparent(true);
        return box;
    }
}
