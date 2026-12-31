package com.tibeb.ui.fx;

import com.tibeb.domain.AuthorizationException;
import com.tibeb.domain.DuplicateOrConflictException;
import com.tibeb.domain.PersistenceException;
import com.tibeb.domain.ValidationException;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Centralized JavaFX error mapping and themed modal message, confirmation, and input dialogs.
 */
public final class FxDialogs {

    private static final Logger LOG = LoggerFactory.getLogger(FxDialogs.class);

    private FxDialogs() {
    }

    public static void handleError(Window owner, String actionLabel, Throwable throwable, Runnable onAuthLost) {
        Throwable root = unwrap(throwable);
        String action = (actionLabel == null || actionLabel.isBlank()) ? "Operation" : actionLabel;
        if (root instanceof AuthorizationException) {
            LOG.warn("{} blocked by authorization: {}", action, root.getMessage());
            if (onAuthLost != null) {
                onAuthLost.run();
            }
            showMessage(owner, "Administrator Authorization Required", root.getMessage(), FxTheme.BannerKind.WARN);
            return;
        }
        if (root instanceof ValidationException) {
            LOG.warn("{} validation error: {}", action, root.getMessage());
            showMessage(owner, "Validation Error — " + action, root.getMessage(), FxTheme.BannerKind.WARN);
            return;
        }
        if (root instanceof DuplicateOrConflictException) {
            LOG.warn("{} conflict: {}", action, root.getMessage());
            showMessage(owner, "Business Rule / Conflict — " + action, root.getMessage(), FxTheme.BannerKind.WARN);
            return;
        }
        if (root instanceof PersistenceException) {
            LOG.error("{} persistence failure", action, root);
            showMessage(owner, "Database / File Error — " + action, root.getMessage(), FxTheme.BannerKind.DANGER);
            return;
        }
        LOG.error("{} unexpected failure", action, root);
        String msg = root.getMessage() != null && !root.getMessage().isBlank()
                ? root.getMessage()
                : root.getClass().getSimpleName();
        showMessage(owner, "Unexpected Application Error",
                "Unexpected error during " + action + ":\n" + msg, FxTheme.BannerKind.DANGER);
    }

    public static Throwable unwrap(Throwable throwable) {
        Throwable cur = throwable;
        while ((cur instanceof ExecutionException || cur instanceof CompletionException)
                && cur.getCause() != null) {
            cur = cur.getCause();
        }
        return cur == null ? new IllegalStateException("Unknown error") : cur;
    }

    public static void showMessage(Window owner, String title, String message, FxTheme.BannerKind kind) {
        Stage dialog = createModalStage(owner, title);
        Label heading = new Label(title);
        heading.getStyleClass().add("tibeb-section-title");
        Label body = new Label(message == null ? "" : message);
        body.setWrapText(true);
        body.setMaxWidth(420);

        Button ok = FxTheme.primaryButton("OK");
        ok.setDefaultButton(true);
        ok.setOnAction(e -> dialog.close());
        FlowPane buttons = FxTheme.buttonRow(ok);
        buttons.setAlignment(Pos.CENTER_RIGHT);

        String badgeText = kind == FxTheme.BannerKind.SUCCESS ? "Complete"
                : (kind == FxTheme.BannerKind.DANGER ? "Action failed"
                : (kind == FxTheme.BannerKind.WARN ? "Attention" : "Notice"));
        VBox content = new VBox(12,
                FxTheme.feedbackBanner(badgeText, kind, null),
                heading,
                body);
        VBox.setVgrow(body, Priority.ALWAYS);

        showModalLayout(dialog, content, buttons);
    }

    public static boolean confirmDelete(Window owner, String title, String message, String confirmLabel) {
        return confirmAction(owner, title, message,
                confirmLabel == null || confirmLabel.isBlank() ? "Delete" : confirmLabel,
                FxTheme.BannerKind.DANGER);
    }

    public static boolean confirmWarning(Window owner, String title, String message, String confirmLabel) {
        return confirmAction(owner, title, message,
                confirmLabel == null || confirmLabel.isBlank() ? "Continue" : confirmLabel,
                FxTheme.BannerKind.WARN);
    }

    private static boolean confirmAction(Window owner, String title, String message,
                                         String confirmLabel, FxTheme.BannerKind kind) {
        AtomicBoolean confirmed = new AtomicBoolean(false);
        Stage dialog = createModalStage(owner, title);

        Label heading = new Label(title);
        heading.getStyleClass().add("tibeb-section-title");
        Label body = new Label(message == null ? "" : message);
        body.setWrapText(true);
        body.setMaxWidth(420);

        Button cancel = FxTheme.secondaryButton("Cancel");
        Button confirm = kind == FxTheme.BannerKind.DANGER
                ? FxTheme.primaryButton(confirmLabel)
                : FxTheme.goldButton(confirmLabel);
        cancel.setCancelButton(true);
        cancel.setOnAction(e -> dialog.close());
        confirm.setOnAction(e -> {
            confirmed.set(true);
            dialog.close();
        });

        FlowPane buttons = FxTheme.buttonRow(cancel, confirm);
        buttons.setAlignment(Pos.CENTER_RIGHT);
        showModalLayout(dialog, new VBox(10, FxTheme.feedbackBanner("Confirmation required", kind, null), heading, body), buttons);
        return confirmed.get();
    }

    public static Optional<String> promptText(Window owner, String title, String message, String initialValue) {
        AtomicReference<String> accepted = new AtomicReference<>();
        Stage dialog = createModalStage(owner, title);

        Label heading = new Label(title);
        heading.getStyleClass().add("tibeb-section-title");
        Label body = new Label(message == null ? "" : message);
        body.setWrapText(true);
        body.setMaxWidth(420);

        TextField input = new TextField(initialValue == null ? "" : initialValue);
        input.setPrefWidth(360);

        Button cancel = FxTheme.secondaryButton("Cancel");
        Button confirm = FxTheme.primaryButton("Confirm");
        cancel.setCancelButton(true);
        confirm.setDefaultButton(true);
        cancel.setOnAction(e -> dialog.close());
        confirm.setOnAction(e -> {
            accepted.set(input.getText());
            dialog.close();
        });
        input.setOnAction(e -> confirm.fire());

        FlowPane buttons = FxTheme.buttonRow(cancel, confirm);
        buttons.setAlignment(Pos.CENTER_RIGHT);
        showModalLayout(dialog, new VBox(10, heading, body, input), buttons);
        return Optional.ofNullable(accepted.get());
    }

    private static Stage createModalStage(Window owner, String title) {
        Stage dialog = new Stage();
        dialog.setTitle(title);
        dialog.initModality(Modality.APPLICATION_MODAL);
        if (owner != null) {
            dialog.initOwner(owner);
        }
        TibebFxApp.applyWindowIcons(dialog);
        dialog.setResizable(false);
        return dialog;
    }

    private static void showModalLayout(Stage dialog, VBox content, FlowPane buttons) {
        VBox root = new VBox(0);
        root.getStyleClass().add("tibeb-card");
        root.setPadding(Insets.EMPTY);

        VBox inner = new VBox(14, content, buttons);
        inner.setPadding(new Insets(16, 20, 18, 20));
        root.getChildren().addAll(TibebVectorArt.tibebBorder(8), inner);

        Scene scene = new Scene(root);
        scene.getStylesheets().add(FxFonts.stylesheetUrl());
        dialog.setScene(scene);
        dialog.sizeToScene();
        dialog.showAndWait();
    }
}
