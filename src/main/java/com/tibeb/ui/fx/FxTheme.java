package com.tibeb.ui.fx;

import javafx.collections.ListChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * Design tokens and flat 30px/3px JavaFX control helpers aligned with tibeb.css.
 */
public final class FxTheme {

    public static final String HEADER_BG = "#1F120C";
    public static final String SIDEBAR_BG = "#3B2218";
    public static final String PAGE_BG = "#FBF4E8";
    public static final String CREAM_BG = "#F6EBD7";
    public static final String RED = "#A8321F";
    public static final String GOLD = "#E0A12E";
    public static final String GREEN = "#3F6A3A";
    public static final String MUTED_INK = "#6B574A";
    public static final String BORDER_SAND = "#E2D4BE";

    public enum BannerKind {
        INFO("tibeb-banner-info"),
        SUCCESS("tibeb-banner-success"),
        WARN("tibeb-banner-warn"),
        DANGER("tibeb-banner-danger");

        private final String styleClass;

        BannerKind(String styleClass) {
            this.styleClass = styleClass;
        }

        public String styleClass() {
            return styleClass;
        }
    }

    private FxTheme() {
    }

    public static Button primaryButton(String text) {
        return styledButton(text, "tibeb-btn-primary");
    }

    public static Button goldButton(String text) {
        return styledButton(text, "tibeb-btn-gold");
    }

    public static Button secondaryButton(String text) {
        return styledButton(text, "tibeb-btn-secondary");
    }

    public static Button greenButton(String text) {
        return styledButton(text, "tibeb-btn-green");
    }

    public static Button quietButton(String text) {
        return styledButton(text, "tibeb-btn-quiet");
    }

    public static Button dangerLinkButton(String text) {
        return styledButton(text, "tibeb-btn-danger-link");
    }

    public static Button headerGhostButton(String text) {
        return styledButton(text, "tibeb-btn-header-ghost");
    }

    private static Button styledButton(String text, String styleClass) {
        Button btn = new Button(text);
        btn.getStyleClass().add(styleClass);
        return btn;
    }

    public static FlowPane buttonRow(Node... nodes) {
        FlowPane row = new FlowPane(8, 8);
        row.setAlignment(Pos.CENTER_LEFT);
        if (nodes != null) {
            row.getChildren().addAll(nodes);
        }
        return row;
    }

    public static VBox card(String title, Node body) {
        VBox box = new VBox(10);
        box.getStyleClass().add("tibeb-card");
        if (title != null && !title.isBlank()) {
            Label head = new Label(title);
            head.getStyleClass().add("tibeb-card-header");
            head.setMaxWidth(Double.MAX_VALUE);
            box.getChildren().add(head);
        }
        if (body != null) {
            VBox.setVgrow(body, Priority.ALWAYS);
            box.getChildren().add(body);
        }
        return box;
    }

    public static HBox screenHeader(String geezEyebrow, String title, String subtitle, Node rightAccessory) {
        VBox left = new VBox(2);
        if (geezEyebrow != null && !geezEyebrow.isBlank()) {
            Label eyebrow = new Label(geezEyebrow);
            eyebrow.getStyleClass().add("tibeb-geez-eyebrow");
            left.getChildren().add(eyebrow);
        }
        Label heading = new Label(title);
        heading.getStyleClass().add("tibeb-title");
        left.getChildren().add(heading);
        if (subtitle != null && !subtitle.isBlank()) {
            Label sub = new Label(subtitle);
            sub.getStyleClass().add("tibeb-subtitle");
            sub.setWrapText(true);
            left.getChildren().add(sub);
        }
        HBox row = new HBox(16);
        row.setAlignment(Pos.BOTTOM_LEFT);
        HBox.setHgrow(left, Priority.ALWAYS);
        row.getChildren().add(left);
        if (rightAccessory != null) {
            row.getChildren().add(rightAccessory);
        }
        return row;
    }

    public static HBox feedbackBanner(String message, BannerKind kind, Runnable onDismiss) {
        HBox bar = new HBox(10);
        bar.setAlignment(Pos.CENTER_LEFT);
        BannerKind safeKind = kind != null ? kind : BannerKind.INFO;
        bar.getStyleClass().add(safeKind.styleClass());
        Color ink = switch (safeKind) {
            case SUCCESS -> Color.web("#2B4B27");
            case WARN -> Color.web("#5A3D08");
            case DANGER -> Color.web("#7C2214");
            case INFO -> Color.web("#3B2218");
        };
        Label msg = new Label();
        msg.setWrapText(true);
        FxFonts.applyMixedText(msg, message == null ? "" : message, 13.0, ink, false, false, true);
        HBox.setHgrow(msg, Priority.ALWAYS);
        bar.getChildren().add(msg);
        if (onDismiss != null) {
            Button dismiss = quietButton("Dismiss");
            dismiss.setOnAction(e -> onDismiss.run());
            bar.getChildren().add(dismiss);
        }
        return bar;
    }

    public static <S> void installEthiopicTextColumn(TableColumn<S, String> column) {
        column.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                    setContentDisplay(ContentDisplay.TEXT_ONLY);
                } else if (FxFonts.containsEthiopic(item)) {
                    setText(item);
                    setGraphic(FxFonts.createMixedTextFlow(item, 13.0, Color.web("#1F120C"), false, false));
                    setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
                } else {
                    setGraphic(null);
                    setText(item);
                    setContentDisplay(ContentDisplay.TEXT_ONLY);
                }
            }
        });
    }

    public static Label statusBadge(String value) {
        Label badge = new Label(value == null ? "" : value);
        String norm = value == null ? "" : value.trim().toUpperCase();
        if (norm.contains("ACTIVE") || norm.contains("RECORDED") || norm.contains("CURRENT")) {
            badge.getStyleClass().add("tibeb-badge-active");
        } else if (norm.contains("REVOKED") || norm.contains("ARCHIVED")
                || norm.contains("VOIDED") || norm.contains("INACTIVE")) {
            badge.getStyleClass().add("tibeb-badge-danger");
        } else {
            badge.getStyleClass().add("tibeb-badge-gold");
        }
        return badge;
    }

    public static <S> void installStatusBadgeColumn(TableColumn<S, String> column) {
        column.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null || item.isBlank()) {
                    setText(null);
                    setGraphic(null);
                } else {
                    setText(null);
                    setGraphic(statusBadge(item));
                    setPadding(new Insets(2, 6, 2, 6));
                }
            }
        });
    }

    public static HBox passwordToggleRow(PasswordField passwordField) {
        TextField plainField = new TextField();
        plainField.textProperty().bindBidirectional(passwordField.textProperty());
        plainField.promptTextProperty().bind(passwordField.promptTextProperty());
        plainField.onActionProperty().bind(passwordField.onActionProperty());
        plainField.disableProperty().bind(passwordField.disableProperty());
        plainField.setVisible(false);
        plainField.setManaged(false);
        plainField.setMinWidth(0);
        plainField.setMaxWidth(Double.MAX_VALUE);

        passwordField.setMinWidth(0);
        passwordField.setMaxWidth(Double.MAX_VALUE);

        passwordField.getStyleClass().addListener((ListChangeListener<String>) change -> {
            boolean hasError = passwordField.getStyleClass().contains("tibeb-field-error");
            if (hasError && !plainField.getStyleClass().contains("tibeb-field-error")) {
                plainField.getStyleClass().add("tibeb-field-error");
            } else if (!hasError) {
                plainField.getStyleClass().remove("tibeb-field-error");
            }
        });

        ToggleButton showToggle = new ToggleButton("Show");
        showToggle.getStyleClass().add("tibeb-toggle-inline");
        showToggle.setAccessibleText("Show or hide password");
        showToggle.setMinWidth(Region.USE_PREF_SIZE);
        showToggle.disableProperty().bind(passwordField.disableProperty());
        showToggle.selectedProperty().addListener((obs, oldVal, shown) -> {
            showToggle.setText(shown ? "Hide" : "Show");
            plainField.setVisible(shown);
            plainField.setManaged(shown);
            passwordField.setVisible(!shown);
            passwordField.setManaged(!shown);
            if (showToggle.isFocused()) {
                TextField active = shown ? plainField : passwordField;
                active.requestFocus();
                active.positionCaret(active.getText().length());
            }
        });

        passwordField.getProperties().put("tibeb.plainMirror", plainField);
        passwordField.getProperties().put("tibeb.showToggle", showToggle);
        passwordField.getProperties().put("tibeb.resetMask", (Runnable) () -> showToggle.setSelected(false));

        StackPane inputStack = new StackPane(passwordField, plainField);
        inputStack.setMinWidth(0);
        HBox.setHgrow(inputStack, Priority.ALWAYS);

        HBox row = new HBox(6, inputStack, showToggle);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setMinWidth(0);
        row.setMaxWidth(Double.MAX_VALUE);
        return row;
    }

    public static void clearMaskedPassword(PasswordField passwordField) {
        if (passwordField == null) {
            return;
        }
        passwordField.clear();
        Object reset = passwordField.getProperties().get("tibeb.resetMask");
        if (reset instanceof Runnable r) {
            r.run();
        }
    }

    public static LocalDate parseIsoDate(String text, String fieldLabel) {
        String trimmed = text == null ? "" : text.trim();
        if (trimmed.isEmpty()) {
            throw new com.tibeb.domain.ValidationException(fieldLabel + " is required (YYYY-MM-DD).");
        }
        try {
            return LocalDate.parse(trimmed);
        } catch (DateTimeParseException ex) {
            throw new com.tibeb.domain.ValidationException(
                    fieldLabel + " must use YYYY-MM-DD format: " + trimmed);
        }
    }
}
