package com.tibeb.ui.fx;

import com.tibeb.domain.ValidationException;
import com.tibeb.service.AccountSession;
import com.tibeb.service.AdminSummary;
import com.tibeb.service.AuthService;
import com.tibeb.service.GoogleAuthService;
import com.tibeb.service.PasswordPolicy;
import com.tibeb.service.ValidationSupport;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Themed JavaFX 24 authentication dialogs:
 * - First-Run Administrator Setup (Full Name, Email, 8+ Password + Show/Hide, Confirm)
 * - Sign In (Email or Legacy Username + Password + Show/Hide, optional Google Sign-In when configured)
 * - Create Account (Full Name, Email, 8+ Password + Show/Hide, Confirm, optional Google when configured)
 * - Change / Set Password (with Show/Hide and confirmation)
 * - Account Information (Role, Full Name, Email, Change Password, optional Google link when configured)
 */
public final class FxAuthDialogs {

    private static final double FIELD_PREF_WIDTH = 276.0;

    public record SignInOutcome(AccountSession session, boolean openRegisterRequested) {
    }

    public record RegisterOutcome(AccountSession session, boolean openSignInRequested) {
    }

    private FxAuthDialogs() {
    }

    public static AdminSummary showFirstAdminSetup(Window owner,
                                                   AuthService authService,
                                                   Consumer<String> statusSink) {
        FirstAdminSetupDialog dialog = new FirstAdminSetupDialog(owner, authService, statusSink);
        dialog.showAndWait();
        return dialog.authenticatedAdmin;
    }

    public static SignInOutcome showSignIn(Window owner,
                                           AuthService authService,
                                           Consumer<String> statusSink) {
        AdminLoginDialog dialog = new AdminLoginDialog(owner, authService, statusSink);
        dialog.showAndWait();
        return new SignInOutcome(dialog.authenticatedSession, dialog.openRegisterRequested);
    }

    public static AdminSummary showLogin(Window owner,
                                         AuthService authService,
                                         Consumer<String> statusSink) {
        AdminLoginDialog dialog = new AdminLoginDialog(owner, authService, statusSink);
        dialog.showAndWait();
        return dialog.authenticatedAdmin;
    }

    public static RegisterOutcome showRegisterAccount(Window owner,
                                                      AuthService authService,
                                                      Consumer<String> statusSink) {
        RegisterAccountDialog dialog = new RegisterAccountDialog(owner, authService, statusSink);
        dialog.showAndWait();
        return new RegisterOutcome(dialog.authenticatedSession, dialog.openSignInRequested);
    }

    public static boolean showChangePassword(Window owner,
                                             AuthService authService,
                                             Consumer<String> statusSink,
                                             Runnable onAuthLost) {
        ChangePasswordDialog dialog = new ChangePasswordDialog(owner, authService, statusSink, onAuthLost);
        dialog.showAndWait();
        return dialog.succeeded;
    }

    public static boolean showAccountInfo(Window owner,
                                          AuthService authService,
                                          Consumer<String> statusSink,
                                          Runnable onSessionChanged) {
        AccountInfoDialog dialog = new AccountInfoDialog(owner, authService, statusSink, onSessionChanged);
        dialog.showAndWait();
        return dialog.updated;
    }

    private abstract static class BaseAuthStage extends Stage {
        final HBox errorBannerHost = new HBox();
        final VBox formCardBody = new VBox(10);
        boolean submissionInFlight;
        private Control[] activeErrorControls = new Control[0];
        private final Map<Control, Label> fieldHintLabels = new IdentityHashMap<>();

        BaseAuthStage(Window owner, String windowTitle, String geezEyebrow, String heading, String subtitle) {
            setTitle(windowTitle);
            initModality(Modality.APPLICATION_MODAL);
            if (owner != null) {
                initOwner(owner);
            }
            TibebFxApp.applyWindowIcons(this);
            setResizable(false);

            Label eyebrow = new Label(geezEyebrow);
            eyebrow.getStyleClass().add("tibeb-geez-eyebrow");
            HBox eyebrowRow = new HBox(8, TibebVectorArt.brandMark(24), eyebrow);
            eyebrowRow.setAlignment(Pos.CENTER_LEFT);

            Label titleLbl = new Label(heading);
            titleLbl.getStyleClass().add("tibeb-title");

            Label subLbl = new Label(subtitle);
            subLbl.getStyleClass().add("tibeb-subtitle");
            subLbl.setWrapText(true);
            subLbl.setMaxWidth(470);

            errorBannerHost.setVisible(false);
            errorBannerHost.setManaged(false);
            errorBannerHost.setMinWidth(0);
            errorBannerHost.setPrefWidth(470);
            errorBannerHost.setMaxWidth(470);

            VBox root = new VBox(0);
            root.setMaxWidth(556);
            root.setStyle("-fx-background-color: #FFFDF9; -fx-border-color: #E2D4BE; -fx-border-width: 1px;");

            VBox inner = new VBox(12, eyebrowRow, titleLbl, subLbl, errorBannerHost, formCardBody);
            inner.setPadding(new Insets(18, 22, 20, 22));
            inner.setMaxWidth(554);
            root.getChildren().addAll(TibebVectorArt.tibebBorder(8), inner);

            Scene scene = new Scene(root);
            scene.getStylesheets().add(FxFonts.stylesheetUrl());
            setScene(scene);
        }

        void addFieldRow(GridPane grid, int row, String labelText, TextField field) {
            field.setPrefWidth(FIELD_PREF_WIDTH);
            addRowWithHint(grid, row, labelText, field, field);
        }

        void addPasswordRow(GridPane grid, int row, String labelText, PasswordField passwordField) {
            HBox toggleRow = FxTheme.passwordToggleRow(passwordField);
            toggleRow.setPrefWidth(FIELD_PREF_WIDTH);
            addRowWithHint(grid, row, labelText, passwordField, toggleRow);
        }

        private void addRowWithHint(GridPane grid, int row, String labelText, Control primaryField, Node inputControl) {
            Label hint = new Label();
            hint.getStyleClass().add("tibeb-error-hint");
            hint.setWrapText(true);
            hint.setMaxWidth(FIELD_PREF_WIDTH);
            hint.setVisible(false);
            hint.setManaged(false);
            fieldHintLabels.put(primaryField, hint);

            VBox wrapper = new VBox(3, inputControl, hint);
            wrapper.setMinWidth(0);
            wrapper.setMaxWidth(Double.MAX_VALUE);
            FxAdminUi.addFormRow(grid, row, labelText, wrapper);
        }

        void setButtonsRow(FlowPane buttons) {
            buttons.setAlignment(Pos.CENTER_RIGHT);
            formCardBody.getChildren().add(buttons);
            sizeToScene();
        }

        void showFeedback(String message, FxTheme.BannerKind kind, Control... errorControls) {
            clearAllFieldErrors();
            this.activeErrorControls = errorControls != null ? errorControls : new Control[0];
            HBox banner = FxTheme.feedbackBanner(message, kind, () -> clearInlineError(activeErrorControls));
            double hostWidth = errorBannerHost.getWidth() > 0 ? Math.min(480.0, errorBannerHost.getWidth()) : 470.0;
            banner.setMinWidth(0);
            banner.setPrefWidth(hostWidth);
            banner.setMaxWidth(hostWidth);
            if (!banner.getChildren().isEmpty() && banner.getChildren().get(0) instanceof Region msgRegion) {
                msgRegion.setMinWidth(0);
                msgRegion.setPrefWidth(hostWidth - 125.0);
                msgRegion.setMaxWidth(hostWidth - 125.0);
            }
            if (banner.getChildren().size() > 1 && banner.getChildren().get(1) instanceof Region dismissRegion) {
                dismissRegion.setMinWidth(Region.USE_PREF_SIZE);
            }
            HBox.setHgrow(banner, Priority.ALWAYS);
            errorBannerHost.getChildren().setAll(banner);
            errorBannerHost.setVisible(true);
            errorBannerHost.setManaged(true);
            for (Control c : this.activeErrorControls) {
                if (c != null && !c.getStyleClass().contains("tibeb-field-error")) {
                    c.getStyleClass().add("tibeb-field-error");
                }
            }
            resizeDialog();
        }

        void showFieldValidationError(Control primaryField, String message, Control... extraHighlightControls) {
            clearAllFieldErrors();
            Control[] merged = mergeControls(primaryField, extraHighlightControls);
            showFeedback(message, FxTheme.BannerKind.DANGER, merged);
            showFieldHintOnly(primaryField, message);
            resizeDialog();
        }

        private void showFieldHintOnly(Control field, String message) {
            Label hint = fieldHintLabels.get(field);
            if (hint != null && message != null && !message.isBlank()) {
                hint.setText(message);
                hint.setVisible(true);
                hint.setManaged(true);
            }
        }

        void showInlineError(String message, Control... errorControls) {
            showFeedback(message, FxTheme.BannerKind.DANGER, errorControls);
            if (errorControls != null && errorControls.length == 1 && errorControls[0] != null) {
                showFieldHintOnly(errorControls[0], message);
                resizeDialog();
            }
        }

        void clearInlineError(Control... controlsToReset) {
            errorBannerHost.getChildren().clear();
            errorBannerHost.setVisible(false);
            errorBannerHost.setManaged(false);
            Control[] target = (controlsToReset != null && controlsToReset.length > 0)
                    ? controlsToReset
                    : activeErrorControls;
            if (target != null) {
                for (Control c : target) {
                    clearSingleFieldError(c);
                }
            }
            clearAllFieldHints();
            activeErrorControls = new Control[0];
            resizeDialog();
        }

        private void clearSingleFieldError(Control c) {
            if (c != null) {
                c.getStyleClass().remove("tibeb-field-error");
            }
            Label hint = fieldHintLabels.get(c);
            if (hint != null) {
                hint.setText("");
                hint.setVisible(false);
                hint.setManaged(false);
            }
        }

        private void clearAllFieldHints() {
            for (Label hint : fieldHintLabels.values()) {
                hint.setText("");
                hint.setVisible(false);
                hint.setManaged(false);
            }
        }

        private void clearAllFieldErrors() {
            if (activeErrorControls != null) {
                for (Control c : activeErrorControls) {
                    clearSingleFieldError(c);
                }
            }
            clearAllFieldHints();
        }

        private void resizeDialog() {
            sizeToScene();
            if (isShowing()) {
                Platform.runLater(this::sizeToScene);
            }
        }

        void installClearOnEdit(TextField field, Control... relatedControls) {
            field.textProperty().addListener((obs, o, n) -> {
                clearSingleFieldError(field);
                if (relatedControls != null) {
                    for (Control related : relatedControls) {
                        clearSingleFieldError(related);
                    }
                }
                if (errorBannerHost.isVisible() && n != null && !n.isEmpty()) {
                    clearInlineError(relatedControls);
                }
            });
        }

        static void focusInput(TextField field) {
            if (field == null) {
                return;
            }
            Object mirror = field.getProperties().get("tibeb.plainMirror");
            if (mirror instanceof TextField plain && plain.isVisible()) {
                plain.requestFocus();
            } else {
                field.requestFocus();
            }
        }

        private static Control[] mergeControls(Control first, Control[] rest) {
            if (rest == null || rest.length == 0) {
                return new Control[]{first};
            }
            Control[] out = new Control[rest.length + 1];
            out[0] = first;
            System.arraycopy(rest, 0, out, 1, rest.length);
            return out;
        }

        Control matchFieldFromMessage(String message, TextField fullNameField, TextField emailField,
                                      PasswordField currentField, PasswordField passwordField) {
            if (message == null) {
                return null;
            }
            String lower = message.toLowerCase(Locale.ROOT);
            if (lower.contains("full name")) {
                return fullNameField;
            }
            if (lower.contains("current password")) {
                return currentField;
            }
            if (lower.contains("email")) {
                return emailField;
            }
            if (lower.contains("password")) {
                return passwordField;
            }
            return null;
        }

        <T> void runAuthTask(String actionLabel,
                             Callable<T> backgroundTask,
                             Consumer<T> onSuccess,
                             Consumer<String> statusSink,
                             Runnable onAuthLost,
                             Runnable resetControls,
                             Runnable onFailureFocus,
                             Control... errorControls) {
            runAuthTask(actionLabel, backgroundTask, onSuccess, statusSink, onAuthLost, resetControls,
                    onFailureFocus, null, errorControls);
        }

        <T> void runAuthTask(String actionLabel,
                             Callable<T> backgroundTask,
                             Consumer<T> onSuccess,
                             Consumer<String> statusSink,
                             Runnable onAuthLost,
                             Runnable resetControls,
                             Runnable onFailureFocus,
                             java.util.function.Function<String, Control> fieldMatcher,
                             Control... errorControls) {
            if (submissionInFlight) {
                return;
            }
            submissionInFlight = true;
            if (statusSink != null) {
                statusSink.accept("Working: " + actionLabel + "...");
            }
            Thread worker = new Thread(() -> {
                T result = null;
                Throwable failure = null;
                try {
                    result = backgroundTask.call();
                } catch (Throwable ex) {
                    failure = FxDialogs.unwrap(ex);
                }
                final T okVal = result;
                final Throwable failVal = failure;
                Platform.runLater(() -> {
                    submissionInFlight = false;
                    if (resetControls != null) {
                        resetControls.run();
                    }
                    if (failVal == null) {
                        if (statusSink != null) {
                            statusSink.accept("Ready — " + actionLabel + " complete.");
                        }
                        if (onSuccess != null) {
                            onSuccess.accept(okVal);
                        }
                    } else {
                        if (failVal instanceof com.tibeb.domain.AuthorizationException && onAuthLost != null) {
                            onAuthLost.run();
                        }
                        if (statusSink != null) {
                            statusSink.accept("Attention needed: " + actionLabel);
                        }
                        String msg = failVal.getMessage() != null && !failVal.getMessage().isBlank()
                                ? failVal.getMessage()
                                : failVal.getClass().getSimpleName();
                        Control specific = fieldMatcher != null ? fieldMatcher.apply(msg) : null;
                        if (specific != null) {
                            showFieldValidationError(specific, msg);
                            if (specific instanceof TextField tf) {
                                Platform.runLater(() -> focusInput(tf));
                            }
                        } else {
                            showInlineError(msg, errorControls);
                            if (onFailureFocus != null) {
                                Platform.runLater(onFailureFocus);
                            }
                        }
                    }
                });
            }, "tibeb-fx-auth-worker");
            worker.setDaemon(true);
            worker.start();
        }
    }

    public static final class FirstAdminSetupDialog extends BaseAuthStage {
        public final TextField fullNameField = new TextField();
        public final TextField emailField = new TextField();
        public final PasswordField passwordField = new PasswordField();
        public final PasswordField confirmField = new PasswordField();
        public final Button submitButton = FxTheme.primaryButton("Create and sign in");
        public final Button visitorButton = FxTheme.secondaryButton("Continue as visitor");
        public AdminSummary authenticatedAdmin;

        public FirstAdminSetupDialog(Window owner, AuthService authService, Consumer<String> statusSink) {
            super(owner,
                    "TIBEB First-Run Administrator Setup",
                    "እንኳን ደህና መጡ",
                    "First-run admin setup",
                    "Create the administrator account for this local TIBEB app, or continue as a read-only visitor.");

            emailField.setPromptText("admin@example.com");

            GridPane grid = FxAdminUi.createFormGrid();
            addFieldRow(grid, 0, "Full Name *:", fullNameField);
            addFieldRow(grid, 1, "Email Address *:", emailField);
            addPasswordRow(grid, 2, "Password (" + PasswordPolicy.MIN_LENGTH + "+ chars) *:", passwordField);
            addPasswordRow(grid, 3, "Confirm Password *:", confirmField);

            Label policyNote = new Label("Use at least " + PasswordPolicy.MIN_LENGTH
                    + " characters. Avoid common words like password123 or sequences like 12345678.");
            policyNote.getStyleClass().add("tibeb-subtitle");
            policyNote.setWrapText(true);
            policyNote.setMaxWidth(450);

            formCardBody.getChildren().addAll(grid, policyNote);

            visitorButton.setCancelButton(true);
            submitButton.setDefaultButton(true);
            visitorButton.setOnAction(e -> close());
            submitButton.setOnAction(e -> submit(authService, statusSink));
            fullNameField.setOnAction(e -> focusInput(emailField));
            emailField.setOnAction(e -> focusInput(passwordField));
            passwordField.setOnAction(e -> focusInput(confirmField));
            confirmField.setOnAction(e -> submit(authService, statusSink));
            setOnShown(e -> Platform.runLater(() -> focusInput(fullNameField)));

            installClearOnEdit(fullNameField, fullNameField);
            installClearOnEdit(emailField, emailField);
            installClearOnEdit(passwordField, passwordField, confirmField);
            installClearOnEdit(confirmField, passwordField, confirmField);

            setButtonsRow(FxTheme.buttonRow(visitorButton, submitButton));
        }

        private void submit(AuthService authService, Consumer<String> statusSink) {
            if (submissionInFlight || submitButton.isDisabled()) {
                return;
            }
            String fullName = fullNameField.getText();
            String email = emailField.getText();
            char[] pw = passwordField.getText().toCharArray();
            char[] confirm = confirmField.getText().toCharArray();
            FxTheme.clearMaskedPassword(passwordField);
            FxTheme.clearMaskedPassword(confirmField);

            try {
                ValidationSupport.requireNonBlank(fullName, "Full name");
            } catch (ValidationException ex) {
                Arrays.fill(pw, '\0');
                Arrays.fill(confirm, '\0');
                showFieldValidationError(fullNameField, ex.getMessage());
                Platform.runLater(() -> focusInput(fullNameField));
                return;
            }
            String normalizedEmail;
            try {
                normalizedEmail = ValidationSupport.normalizeAndValidateEmail(email);
            } catch (ValidationException ex) {
                Arrays.fill(pw, '\0');
                Arrays.fill(confirm, '\0');
                showFieldValidationError(emailField, ex.getMessage());
                Platform.runLater(() -> focusInput(emailField));
                return;
            }
            try {
                PasswordPolicy.validate(pw, normalizedEmail);
            } catch (ValidationException ex) {
                Arrays.fill(pw, '\0');
                Arrays.fill(confirm, '\0');
                showFieldValidationError(passwordField, ex.getMessage());
                Platform.runLater(() -> focusInput(passwordField));
                return;
            }
            if (!Arrays.equals(pw, confirm)) {
                Arrays.fill(pw, '\0');
                Arrays.fill(confirm, '\0');
                showFieldValidationError(confirmField, "Passwords do not match.", passwordField);
                Platform.runLater(() -> focusInput(passwordField));
                return;
            }
            Arrays.fill(confirm, '\0');

            submitButton.setDisable(true);
            visitorButton.setDisable(true);
            char[] loginCopy = Arrays.copyOf(pw, pw.length);

            runAuthTask("Creating initial administrator",
                    () -> {
                        try {
                            authService.createFirstAdministratorWithEmail(fullName, normalizedEmail, pw);
                            authService.signIn(normalizedEmail, loginCopy);
                            return authService.requireAuthenticatedAdmin();
                        } finally {
                            Arrays.fill(pw, '\0');
                            Arrays.fill(loginCopy, '\0');
                        }
                    },
                    admin -> {
                        this.authenticatedAdmin = admin;
                        close();
                    },
                    statusSink,
                    null,
                    () -> {
                        submitButton.setDisable(false);
                        visitorButton.setDisable(false);
                    },
                    () -> focusInput(fullNameField.getText().isBlank() ? fullNameField
                            : (emailField.getText().isBlank() ? emailField : passwordField)),
                    msg -> matchFieldFromMessage(msg, fullNameField, emailField, null, passwordField),
                    fullNameField, emailField, passwordField, confirmField);
        }
    }

    public static final class AdminLoginDialog extends BaseAuthStage {
        public final TextField usernameField = new TextField();
        public final PasswordField passwordField = new PasswordField();
        public final Button signInButton = FxTheme.primaryButton("Sign In");
        public final Button googleButton = FxTheme.secondaryButton("Continue with Google");
        public final Button cancelGoogleButton = FxTheme.dangerLinkButton("Cancel Google Sign-In");
        public final Button createAccountLink = new Button("Need an account? Create one");
        public final Button cancelButton = FxTheme.secondaryButton("Cancel");

        public AccountSession authenticatedSession;
        public AdminSummary authenticatedAdmin;
        public boolean openRegisterRequested;

        private final AtomicReference<GoogleAuthService.CancelHandle> activeCancel = new AtomicReference<>();

        public AdminLoginDialog(Window owner, AuthService authService, Consumer<String> statusSink) {
            super(owner,
                    "Sign In to TIBEB",
                    "ግባ",
                    "Sign in",
                    authService.isGoogleConfigured()
                            ? "Sign in with your email address and password (or admin username), or continue with Google."
                            : "Sign in with your email address and password (or admin username).");

            usernameField.setPromptText("you@example.com or admin username");

            GridPane grid = FxAdminUi.createFormGrid();
            addFieldRow(grid, 0, "Email or Username *:", usernameField);
            addPasswordRow(grid, 1, "Password *:", passwordField);

            createAccountLink.getStyleClass().add("tibeb-link-subtle");

            boolean googleEnabled = authService.isGoogleConfigured();
            googleButton.setVisible(googleEnabled);
            googleButton.setManaged(googleEnabled);
            cancelGoogleButton.setVisible(false);
            cancelGoogleButton.setManaged(false);
            formCardBody.getChildren().addAll(grid, createAccountLink);

            cancelButton.setCancelButton(true);
            signInButton.setDefaultButton(true);
            cancelButton.setOnAction(e -> {
                cancelActiveGoogle();
                close();
            });
            signInButton.setOnAction(e -> submit(authService, statusSink));
            googleButton.setOnAction(e -> startGoogleSignIn(authService, statusSink));
            cancelGoogleButton.setOnAction(e -> cancelActiveGoogle());
            createAccountLink.setOnAction(e -> {
                cancelActiveGoogle();
                this.openRegisterRequested = true;
                close();
            });

            usernameField.setOnAction(e -> {
                if (passwordField.getText().isEmpty()) {
                    focusInput(passwordField);
                } else {
                    submit(authService, statusSink);
                }
            });
            passwordField.setOnAction(e -> submit(authService, statusSink));
            setOnShown(e -> Platform.runLater(() -> focusInput(usernameField)));
            setOnHidden(e -> cancelActiveGoogle());

            installClearOnEdit(usernameField, usernameField);
            installClearOnEdit(passwordField, passwordField);

            setButtonsRow(FxTheme.buttonRow(cancelButton, cancelGoogleButton, googleButton, signInButton));
        }

        private void cancelActiveGoogle() {
            GoogleAuthService.CancelHandle h = activeCancel.getAndSet(null);
            if (h != null) {
                h.cancel();
            }
        }

        private void startGoogleSignIn(AuthService authService, Consumer<String> statusSink) {
            if (submissionInFlight || !authService.isGoogleConfigured()) {
                return;
            }
            GoogleAuthService.CancelHandle cancelHandle = new GoogleAuthService.CancelHandle();
            activeCancel.set(cancelHandle);
            setInputsDisabled(true, true);
            showFeedback("Continue in your browser to authorize Google Sign-In...", FxTheme.BannerKind.INFO);

            runAuthTask("Google sign in",
                    () -> authService.signInWithGoogle(cancelHandle),
                    session -> {
                        activeCancel.set(null);
                        this.authenticatedSession = session;
                        this.authenticatedAdmin = authService.getCurrentAdmin().orElse(null);
                        close();
                    },
                    statusSink,
                    null,
                    () -> {
                        activeCancel.set(null);
                        setInputsDisabled(false, false);
                    },
                    () -> focusInput(usernameField));
        }

        private void setInputsDisabled(boolean busy, boolean googleInFlight) {
            signInButton.setDisable(busy);
            googleButton.setDisable(busy);
            cancelButton.setDisable(busy && !googleInFlight);
            createAccountLink.setDisable(busy);
            cancelGoogleButton.setVisible(googleInFlight);
            cancelGoogleButton.setManaged(googleInFlight);
            sizeToScene();
        }

        private void submit(AuthService authService, Consumer<String> statusSink) {
            if (submissionInFlight || signInButton.isDisabled()) {
                return;
            }
            String identifier = usernameField.getText();
            char[] pw = passwordField.getText().toCharArray();
            FxTheme.clearMaskedPassword(passwordField);

            if (identifier == null || identifier.isBlank()) {
                Arrays.fill(pw, '\0');
                showFieldValidationError(usernameField, "Enter your email address or username.");
                Platform.runLater(() -> focusInput(usernameField));
                return;
            }
            if (pw.length == 0) {
                showFieldValidationError(passwordField, "Enter your password.");
                Platform.runLater(() -> focusInput(passwordField));
                return;
            }

            setInputsDisabled(true, false);
            runAuthTask("Account sign in",
                    () -> {
                        try {
                            return authService.signIn(identifier, pw);
                        } finally {
                            Arrays.fill(pw, '\0');
                        }
                    },
                    session -> {
                        this.authenticatedSession = session;
                        this.authenticatedAdmin = authService.getCurrentAdmin().orElse(null);
                        close();
                    },
                    statusSink,
                    null,
                    () -> setInputsDisabled(false, false),
                    () -> focusInput(usernameField.getText().isBlank() ? usernameField : passwordField),
                    usernameField, passwordField);
        }
    }

    public static final class RegisterAccountDialog extends BaseAuthStage {
        public final TextField fullNameField = new TextField();
        public final TextField emailField = new TextField();
        public final PasswordField passwordField = new PasswordField();
        public final PasswordField confirmField = new PasswordField();
        public final Button createButton = FxTheme.primaryButton("Create Account");
        public final Button googleButton = FxTheme.secondaryButton("Sign up with Google");
        public final Button cancelGoogleButton = FxTheme.dangerLinkButton("Cancel Google");
        public final Button signInLink = new Button("Already have an account? Sign In");
        public final Button cancelButton = FxTheme.secondaryButton("Cancel");

        public AccountSession authenticatedSession;
        public boolean openSignInRequested;

        private final AtomicReference<GoogleAuthService.CancelHandle> activeCancel = new AtomicReference<>();

        public RegisterAccountDialog(Window owner, AuthService authService, Consumer<String> statusSink) {
            super(owner,
                    "Create TIBEB Account",
                    "አዲስ መለያ",
                    "Create account",
                    "Create your TIBEB user account with your name, email address, and an "
                            + PasswordPolicy.MIN_LENGTH + "+ character password.");

            emailField.setPromptText("you@example.com");

            GridPane grid = FxAdminUi.createFormGrid();
            addFieldRow(grid, 0, "Full Name *:", fullNameField);
            addFieldRow(grid, 1, "Email Address *:", emailField);
            addPasswordRow(grid, 2, "Password (" + PasswordPolicy.MIN_LENGTH + "+ chars) *:", passwordField);
            addPasswordRow(grid, 3, "Confirm Password *:", confirmField);

            signInLink.getStyleClass().add("tibeb-link-subtle");
            boolean googleEnabled = authService.isGoogleConfigured();
            googleButton.setVisible(googleEnabled);
            googleButton.setManaged(googleEnabled);
            cancelGoogleButton.setVisible(false);
            cancelGoogleButton.setManaged(false);
            formCardBody.getChildren().addAll(grid, signInLink);

            cancelButton.setCancelButton(true);
            createButton.setDefaultButton(true);
            cancelButton.setOnAction(e -> {
                cancelActiveGoogle();
                close();
            });
            createButton.setOnAction(e -> submit(authService, statusSink));
            googleButton.setOnAction(e -> startGoogleSignUp(authService, statusSink));
            cancelGoogleButton.setOnAction(e -> cancelActiveGoogle());
            signInLink.setOnAction(e -> {
                cancelActiveGoogle();
                this.openSignInRequested = true;
                close();
            });

            fullNameField.setOnAction(e -> focusInput(emailField));
            emailField.setOnAction(e -> focusInput(passwordField));
            passwordField.setOnAction(e -> focusInput(confirmField));
            confirmField.setOnAction(e -> submit(authService, statusSink));
            setOnShown(e -> Platform.runLater(() -> focusInput(fullNameField)));
            setOnHidden(e -> cancelActiveGoogle());

            installClearOnEdit(fullNameField, fullNameField);
            installClearOnEdit(emailField, emailField);
            installClearOnEdit(passwordField, passwordField, confirmField);
            installClearOnEdit(confirmField, passwordField, confirmField);

            setButtonsRow(FxTheme.buttonRow(cancelButton, cancelGoogleButton, googleButton, createButton));
        }

        private void cancelActiveGoogle() {
            GoogleAuthService.CancelHandle h = activeCancel.getAndSet(null);
            if (h != null) {
                h.cancel();
            }
        }

        private void startGoogleSignUp(AuthService authService, Consumer<String> statusSink) {
            if (submissionInFlight || !authService.isGoogleConfigured()) {
                return;
            }
            GoogleAuthService.CancelHandle cancelHandle = new GoogleAuthService.CancelHandle();
            activeCancel.set(cancelHandle);
            setInputsDisabled(true, true);
            showFeedback("Continue in your browser to create your account with Google...", FxTheme.BannerKind.INFO);

            runAuthTask("Google registration",
                    () -> authService.signInWithGoogle(cancelHandle),
                    session -> {
                        activeCancel.set(null);
                        this.authenticatedSession = session;
                        close();
                    },
                    statusSink,
                    null,
                    () -> {
                        activeCancel.set(null);
                        setInputsDisabled(false, false);
                    },
                    () -> focusInput(emailField));
        }

        private void setInputsDisabled(boolean busy, boolean googleInFlight) {
            createButton.setDisable(busy);
            googleButton.setDisable(busy);
            cancelButton.setDisable(busy && !googleInFlight);
            signInLink.setDisable(busy);
            cancelGoogleButton.setVisible(googleInFlight);
            cancelGoogleButton.setManaged(googleInFlight);
            sizeToScene();
        }

        private void submit(AuthService authService, Consumer<String> statusSink) {
            if (submissionInFlight || createButton.isDisabled()) {
                return;
            }
            String fullName = fullNameField.getText();
            String email = emailField.getText();
            char[] pw = passwordField.getText().toCharArray();
            char[] confirm = confirmField.getText().toCharArray();
            FxTheme.clearMaskedPassword(passwordField);
            FxTheme.clearMaskedPassword(confirmField);

            try {
                ValidationSupport.requireNonBlank(fullName, "Full name");
            } catch (ValidationException ex) {
                Arrays.fill(pw, '\0');
                Arrays.fill(confirm, '\0');
                showFieldValidationError(fullNameField, ex.getMessage());
                Platform.runLater(() -> focusInput(fullNameField));
                return;
            }
            String normalizedEmail;
            try {
                normalizedEmail = ValidationSupport.normalizeAndValidateEmail(email);
            } catch (ValidationException ex) {
                Arrays.fill(pw, '\0');
                Arrays.fill(confirm, '\0');
                showFieldValidationError(emailField, ex.getMessage());
                Platform.runLater(() -> focusInput(emailField));
                return;
            }
            try {
                PasswordPolicy.validate(pw, normalizedEmail);
            } catch (ValidationException ex) {
                Arrays.fill(pw, '\0');
                Arrays.fill(confirm, '\0');
                showFieldValidationError(passwordField, ex.getMessage());
                Platform.runLater(() -> focusInput(passwordField));
                return;
            }
            if (!Arrays.equals(pw, confirm)) {
                Arrays.fill(pw, '\0');
                Arrays.fill(confirm, '\0');
                showFieldValidationError(confirmField, "Passwords do not match.", passwordField);
                Platform.runLater(() -> focusInput(passwordField));
                return;
            }
            Arrays.fill(confirm, '\0');

            setInputsDisabled(true, false);
            runAuthTask("Creating user account",
                    () -> {
                        try {
                            return authService.registerUserAndSignIn(fullName, normalizedEmail, pw);
                        } finally {
                            Arrays.fill(pw, '\0');
                        }
                    },
                    session -> {
                        this.authenticatedSession = session;
                        close();
                    },
                    statusSink,
                    null,
                    () -> setInputsDisabled(false, false),
                    () -> focusInput(fullNameField.getText().isBlank() ? fullNameField
                            : (emailField.getText().isBlank() ? emailField : passwordField)),
                    msg -> matchFieldFromMessage(msg, fullNameField, emailField, null, passwordField),
                    fullNameField, emailField, passwordField, confirmField);
        }
    }

    public static final class ChangePasswordDialog extends BaseAuthStage {
        public final PasswordField currentField = new PasswordField();
        public final PasswordField newField = new PasswordField();
        public final PasswordField confirmField = new PasswordField();
        public final Button updateButton = FxTheme.primaryButton("Update password");
        public final Button cancelButton = FxTheme.secondaryButton("Cancel");
        public boolean succeeded;
        private final boolean requireCurrent;
        private final String sessionEmailOrUsername;

        public ChangePasswordDialog(Window owner, AuthService authService,
                                    Consumer<String> statusSink, Runnable onAuthLost) {
            super(owner,
                    "Change Account Password",
                    "የይለፍ ቃል",
                    authService.getCurrentSession().map(s -> s.hasLocalPassword() ? "Change password" : "Set local password").orElse("Change password"),
                    "Use at least " + PasswordPolicy.MIN_LENGTH
                            + " characters and avoid common passwords or simple sequences like 12345678.");

            this.requireCurrent = authService.getCurrentSession().map(AccountSession::hasLocalPassword).orElse(true);
            this.sessionEmailOrUsername = authService.getCurrentSession()
                    .map(s -> !s.email().isBlank() ? s.email() : s.username())
                    .orElse("");

            GridPane grid = FxAdminUi.createFormGrid();
            int r = 0;
            if (requireCurrent) {
                addPasswordRow(grid, r++, "Current Password *:", currentField);
            }
            addPasswordRow(grid, r++, "New Password (" + PasswordPolicy.MIN_LENGTH + "+ chars) *:", newField);
            addPasswordRow(grid, r, "Confirm New Password *:", confirmField);
            formCardBody.getChildren().add(grid);

            cancelButton.setCancelButton(true);
            updateButton.setDefaultButton(true);
            cancelButton.setOnAction(e -> close());
            updateButton.setOnAction(e -> submit(authService, statusSink, onAuthLost));
            currentField.setOnAction(e -> focusInput(newField));
            newField.setOnAction(e -> focusInput(confirmField));
            confirmField.setOnAction(e -> submit(authService, statusSink, onAuthLost));
            setOnShown(e -> Platform.runLater(() -> focusInput(requireCurrent ? currentField : newField)));

            installClearOnEdit(currentField, currentField);
            installClearOnEdit(newField, newField, confirmField);
            installClearOnEdit(confirmField, newField, confirmField);

            setButtonsRow(FxTheme.buttonRow(cancelButton, updateButton));
        }

        private void submit(AuthService authService, Consumer<String> statusSink, Runnable onAuthLost) {
            if (submissionInFlight || updateButton.isDisabled()) {
                return;
            }
            char[] cur = requireCurrent ? currentField.getText().toCharArray() : new char[0];
            char[] next = newField.getText().toCharArray();
            char[] confirm = confirmField.getText().toCharArray();
            FxTheme.clearMaskedPassword(currentField);
            FxTheme.clearMaskedPassword(newField);
            FxTheme.clearMaskedPassword(confirmField);

            if (requireCurrent && cur.length == 0) {
                Arrays.fill(next, '\0');
                Arrays.fill(confirm, '\0');
                showFieldValidationError(currentField, "Enter your current password.");
                Platform.runLater(() -> focusInput(currentField));
                return;
            }
            try {
                PasswordPolicy.validate(next, sessionEmailOrUsername);
            } catch (ValidationException ex) {
                Arrays.fill(cur, '\0');
                Arrays.fill(next, '\0');
                Arrays.fill(confirm, '\0');
                showFieldValidationError(newField, ex.getMessage());
                Platform.runLater(() -> focusInput(newField));
                return;
            }
            if (!Arrays.equals(next, confirm)) {
                Arrays.fill(cur, '\0');
                Arrays.fill(next, '\0');
                Arrays.fill(confirm, '\0');
                showFieldValidationError(confirmField, "New passwords do not match.", newField);
                Platform.runLater(() -> focusInput(requireCurrent ? currentField : newField));
                return;
            }
            Arrays.fill(confirm, '\0');

            updateButton.setDisable(true);
            cancelButton.setDisable(true);
            runAuthTask("Updating account password",
                    () -> {
                        try {
                            if (requireCurrent) {
                                authService.changePassword(cur, next);
                            } else {
                                authService.setLocalPassword(next);
                            }
                            return Boolean.TRUE;
                        } finally {
                            Arrays.fill(cur, '\0');
                            Arrays.fill(next, '\0');
                        }
                    },
                    ok -> {
                        this.succeeded = true;
                        close();
                    },
                    statusSink,
                    onAuthLost,
                    () -> {
                        updateButton.setDisable(false);
                        cancelButton.setDisable(false);
                    },
                    () -> focusInput(requireCurrent ? currentField : newField),
                    msg -> matchFieldFromMessage(msg, null, null, currentField, newField),
                    currentField, newField, confirmField);
        }
    }

    public static final class AccountInfoDialog extends BaseAuthStage {
        public final Label roleValueLabel = new Label();
        public final Label authStatusLabel = new Label();
        public final Label googleStatusLabel = new Label();
        public final Label googleRowHeading = new Label("Google Sign-In:");
        public final TextField fullNameField = new TextField();
        public final TextField emailField = new TextField();

        public final Button saveProfileButton = FxTheme.primaryButton("Save Profile");
        public final Button changePasswordButton = FxTheme.secondaryButton("Change Password...");
        public final Button googleActionButton = FxTheme.secondaryButton("Link Google Account");
        public final Button cancelGoogleButton = FxTheme.dangerLinkButton("Cancel Google");
        public final Button closeButton = FxTheme.secondaryButton("Close");

        public boolean updated;
        private AccountSession sessionSnapshot;
        private final boolean googleConfigured;
        private final AtomicReference<GoogleAuthService.CancelHandle> activeCancel = new AtomicReference<>();

        public AccountInfoDialog(Window owner,
                                 AuthService authService,
                                 Consumer<String> statusSink,
                                 Runnable onSessionChanged) {
            super(owner,
                    "TIBEB Account Information",
                    "የመለያ መረጃ",
                    "Account information",
                    "View your account details, update your name or email address, or change your password.");

            this.googleConfigured = authService.isGoogleConfigured();
            googleRowHeading.setStyle("-fx-font-weight: 600; -fx-text-fill: #3B2218;");
            googleRowHeading.setMinWidth(Region.USE_PREF_SIZE);

            GridPane grid = FxAdminUi.createFormGrid();
            int r = 0;
            FxAdminUi.addFormRow(grid, r++, "Account Role:", roleValueLabel);
            addFieldRow(grid, r++, "Full Name *:", fullNameField);
            addFieldRow(grid, r++, "Email Address *:", emailField);
            FxAdminUi.addFormRow(grid, r++, "Password:", authStatusLabel);

            grid.add(googleRowHeading, 0, r);
            grid.add(googleStatusLabel, 1, r);

            cancelGoogleButton.setVisible(false);
            cancelGoogleButton.setManaged(false);
            FlowPane secondaryActions = FxTheme.buttonRow(changePasswordButton, googleActionButton, cancelGoogleButton);
            formCardBody.getChildren().addAll(grid, secondaryActions);

            saveProfileButton.setDefaultButton(true);
            closeButton.setCancelButton(true);
            closeButton.setOnAction(e -> {
                cancelActiveGoogle();
                close();
            });
            saveProfileButton.setOnAction(e -> saveProfile(authService, statusSink, onSessionChanged));
            changePasswordButton.setOnAction(e -> {
                boolean ok = showChangePassword(this, authService, statusSink, onSessionChanged);
                if (ok) {
                    this.updated = true;
                    authService.getCurrentSession().ifPresent(this::bindSession);
                    showFeedback("Password updated.", FxTheme.BannerKind.SUCCESS);
                    if (onSessionChanged != null) {
                        onSessionChanged.run();
                    }
                }
            });
            googleActionButton.setOnAction(e -> onGoogleAction(authService, statusSink, onSessionChanged));
            cancelGoogleButton.setOnAction(e -> cancelActiveGoogle());
            setOnHidden(e -> cancelActiveGoogle());

            fullNameField.setOnAction(e -> focusInput(emailField));
            emailField.setOnAction(e -> saveProfile(authService, statusSink, onSessionChanged));

            installClearOnEdit(fullNameField, fullNameField);
            installClearOnEdit(emailField, emailField);

            authService.getCurrentSession().ifPresent(this::bindSession);
            setButtonsRow(FxTheme.buttonRow(closeButton, saveProfileButton));
        }

        private void bindSession(AccountSession s) {
            this.sessionSnapshot = s;
            roleValueLabel.setText(s.isAdmin() ? "Administrator (ADMIN)" : "Registered User (USER)");
            roleValueLabel.setStyle("-fx-font-weight: bold; -fx-text-fill: " + (s.isAdmin() ? "#9C3220;" : "#3F6A3A;"));
            fullNameField.setText(s.fullName());
            emailField.setText(s.email());
            authStatusLabel.setText(s.hasLocalPassword()
                    ? "Password set"
                    : "Google sign-in active (you can set a local password below)");
            changePasswordButton.setText(s.hasLocalPassword() ? "Change Password..." : "Set Password...");

            boolean showGoogle = googleConfigured || s.googleLinked();
            googleRowHeading.setVisible(showGoogle);
            googleRowHeading.setManaged(showGoogle);
            googleStatusLabel.setVisible(showGoogle);
            googleStatusLabel.setManaged(showGoogle);
            googleActionButton.setVisible(showGoogle);
            googleActionButton.setManaged(showGoogle);
            if (s.googleLinked()) {
                googleStatusLabel.setText("Connected (" + s.googleEmail() + ")");
                googleActionButton.setText("Disconnect Google");
            } else {
                googleStatusLabel.setText("Not connected");
                googleActionButton.setText("Link Google Account");
            }
            sizeToScene();
        }

        private void cancelActiveGoogle() {
            GoogleAuthService.CancelHandle h = activeCancel.getAndSet(null);
            if (h != null) {
                h.cancel();
            }
        }

        private void saveProfile(AuthService authService, Consumer<String> statusSink, Runnable onSessionChanged) {
            if (submissionInFlight || saveProfileButton.isDisabled() || sessionSnapshot == null) {
                return;
            }
            String fullName = fullNameField.getText();
            String email = emailField.getText();

            try {
                ValidationSupport.requireNonBlank(fullName, "Full name");
            } catch (ValidationException ex) {
                showFieldValidationError(fullNameField, ex.getMessage());
                Platform.runLater(() -> focusInput(fullNameField));
                return;
            }
            String normalizedEmail;
            try {
                normalizedEmail = ValidationSupport.normalizeAndValidateEmail(email);
            } catch (ValidationException ex) {
                showFieldValidationError(emailField, ex.getMessage());
                Platform.runLater(() -> focusInput(emailField));
                return;
            }

            setInputsBusy(true, false);
            runAuthTask("Saving account profile",
                    () -> authService.updateOwnAccountProfile(fullName, normalizedEmail),
                    fresh -> {
                        this.updated = true;
                        bindSession(fresh);
                        showFeedback("Account profile saved.", FxTheme.BannerKind.SUCCESS);
                        if (onSessionChanged != null) {
                            onSessionChanged.run();
                        }
                    },
                    statusSink,
                    onSessionChanged,
                    () -> setInputsBusy(false, false),
                    () -> focusInput(emailField),
                    msg -> matchFieldFromMessage(msg, fullNameField, emailField, null, null),
                    fullNameField, emailField);
        }

        private void onGoogleAction(AuthService authService, Consumer<String> statusSink, Runnable onSessionChanged) {
            if (submissionInFlight || googleActionButton.isDisabled() || sessionSnapshot == null) {
                return;
            }
            if (sessionSnapshot.googleLinked()) {
                setInputsBusy(true, false);
                runAuthTask("Disconnecting Google account",
                        authService::unlinkGoogleFromCurrentAccount,
                        fresh -> {
                            this.updated = true;
                            bindSession(fresh);
                            showFeedback("Google account disconnected.", FxTheme.BannerKind.SUCCESS);
                            if (onSessionChanged != null) {
                                onSessionChanged.run();
                            }
                        },
                        statusSink,
                        onSessionChanged,
                        () -> setInputsBusy(false, false),
                        null);
                return;
            }

            if (!authService.isGoogleConfigured()) {
                showInlineError(authService.getGoogleConfigurationHelp());
                return;
            }

            GoogleAuthService.CancelHandle cancelHandle = new GoogleAuthService.CancelHandle();
            activeCancel.set(cancelHandle);
            setInputsBusy(true, true);
            showFeedback("Complete Google sign-in in your browser to link this account...", FxTheme.BannerKind.INFO);
            runAuthTask("Linking Google account",
                    () -> authService.linkCurrentAccountWithGoogle(cancelHandle),
                    fresh -> {
                        activeCancel.set(null);
                        this.updated = true;
                        bindSession(fresh);
                        showFeedback("Google account linked.", FxTheme.BannerKind.SUCCESS);
                        if (onSessionChanged != null) {
                            onSessionChanged.run();
                        }
                    },
                    statusSink,
                    onSessionChanged,
                    () -> {
                        activeCancel.set(null);
                        setInputsBusy(false, false);
                    },
                    null);
        }

        private void setInputsBusy(boolean busy, boolean googleInFlight) {
            saveProfileButton.setDisable(busy);
            changePasswordButton.setDisable(busy);
            googleActionButton.setDisable(busy);
            closeButton.setDisable(busy && !googleInFlight);
            cancelGoogleButton.setVisible(googleInFlight);
            cancelGoogleButton.setManaged(googleInFlight);
            sizeToScene();
        }
    }
}
