package com.tibeb.ui;

import com.tibeb.domain.ValidationException;
import com.tibeb.service.AdminSummary;
import com.tibeb.service.AuthService;
import com.tibeb.service.PasswordPolicy;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.util.Arrays;
import java.util.function.Consumer;

/**
 * Modal dialogs for #10 Authentication: First-Run Administrator setup, Sign In, and Change Password.
 */
public final class AuthDialogs {

    private AuthDialogs() {
    }

    public static AdminSummary showFirstAdminSetup(Window owner,
                                                   AuthService authService,
                                                   Consumer<String> statusSink) {
        FirstAdminSetupDialog dialog = new FirstAdminSetupDialog(owner, authService, statusSink);
        dialog.setVisible(true);
        return dialog.authenticatedAdmin;
    }

    public static AdminSummary showLogin(Window owner,
                                         AuthService authService,
                                         Consumer<String> statusSink) {
        AdminLoginDialog dialog = new AdminLoginDialog(owner, authService, statusSink);
        dialog.setVisible(true);
        return dialog.authenticatedAdmin;
    }

    public static boolean showChangePassword(Window owner,
                                             AuthService authService,
                                             Consumer<String> statusSink,
                                             Runnable onAuthLost) {
        ChangePasswordDialog dialog = new ChangePasswordDialog(owner, authService, statusSink, onAuthLost);
        dialog.setVisible(true);
        return dialog.succeeded;
    }

    private static JPanel createDialogShell(String headerTitle, String subtitle, JPanel formPanel, JPanel buttonsPanel) {
        JPanel root = new JPanel(new BorderLayout(0, 12));
        root.setBackground(TibebTheme.IVORY);
        root.setBorder(BorderFactory.createEmptyBorder(0, 0, 12, 0));

        JPanel top = new JPanel(new BorderLayout(0, 6));
        top.setBackground(TibebTheme.IVORY);
        top.add(new TibebPatternBanner(8), BorderLayout.NORTH);

        JPanel titleBox = new JPanel(new BorderLayout(0, 2));
        titleBox.setOpaque(false);
        titleBox.setBorder(BorderFactory.createEmptyBorder(8, 16, 4, 16));
        titleBox.add(TibebTheme.createScreenTitle(headerTitle, null), BorderLayout.NORTH);
        if (subtitle != null && !subtitle.isBlank()) {
            JLabel sub = new JLabel("<html><body style='width:380px'>" + TibebTheme.escapeHtml(subtitle) + "</body></html>");
            sub.setFont(TibebTheme.FONT_SMALL);
            sub.setForeground(TibebTheme.MUTED_SLATE);
            titleBox.add(sub, BorderLayout.CENTER);
        }
        top.add(titleBox, BorderLayout.CENTER);

        formPanel.setBackground(TibebTheme.CARD_WHITE);
        formPanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(0, 16, 0, 16),
                TibebTheme.createCardBorder()));

        buttonsPanel.setOpaque(false);
        buttonsPanel.setBorder(BorderFactory.createEmptyBorder(4, 16, 0, 16));

        root.add(top, BorderLayout.NORTH);
        root.add(formPanel, BorderLayout.CENTER);
        root.add(buttonsPanel, BorderLayout.SOUTH);
        return root;
    }

    private static GridBagConstraints labelGbc(int row) {
        GridBagConstraints g = new GridBagConstraints();
        g.gridx = 0;
        g.gridy = row;
        g.anchor = GridBagConstraints.WEST;
        g.insets = new Insets(6, 4, 6, 10);
        return g;
    }

    private static GridBagConstraints fieldGbc(int row) {
        GridBagConstraints g = new GridBagConstraints();
        g.gridx = 1;
        g.gridy = row;
        g.weightx = 1.0;
        g.fill = GridBagConstraints.HORIZONTAL;
        g.insets = new Insets(6, 4, 6, 4);
        return g;
    }

    public static final class FirstAdminSetupDialog extends JDialog {
        final JTextField usernameField = new JTextField(22);
        final JTextField fullNameField = new JTextField(22);
        final JPasswordField passwordField = new JPasswordField(22);
        final JPasswordField confirmField = new JPasswordField(22);
        final JButton submitButton = TibebTheme.createPrimaryButton("Create Administrator & Sign In");
        final JButton visitorButton = TibebTheme.createSecondaryButton("Continue in Visitor Mode");
        AdminSummary authenticatedAdmin;

        public FirstAdminSetupDialog(Window owner, AuthService authService, Consumer<String> statusSink) {
            super(owner, "TIBEB First-Run Administrator Setup", ModalityType.APPLICATION_MODAL);
            JPanel form = new JPanel(new GridBagLayout());
            form.add(new JLabel("Username:"), labelGbc(0));
            form.add(usernameField, fieldGbc(0));
            form.add(new JLabel("Full Name:"), labelGbc(1));
            form.add(fullNameField, fieldGbc(1));
            form.add(new JLabel("Password (" + PasswordPolicy.MIN_LENGTH + "+ chars):"), labelGbc(2));
            form.add(passwordField, fieldGbc(2));
            form.add(new JLabel("Confirm Password:"), labelGbc(3));
            form.add(confirmField, fieldGbc(3));

            JLabel policyNote = new JLabel("<html><body style='width:360px'>Use at least "
                    + PasswordPolicy.MIN_LENGTH
                    + " characters and avoid common words, simple sequences, or your username.</body></html>");
            policyNote.setFont(TibebTheme.FONT_SMALL);
            policyNote.setForeground(TibebTheme.MUTED_SLATE);
            GridBagConstraints noteGbc = fieldGbc(4);
            noteGbc.gridx = 0;
            noteGbc.gridwidth = 2;
            form.add(policyNote, noteGbc);

            JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            buttons.add(visitorButton);
            buttons.add(submitButton);

            visitorButton.addActionListener(e -> dispose());
            submitButton.addActionListener(e -> submit(authService, statusSink));
            getRootPane().setDefaultButton(submitButton);

            setContentPane(createDialogShell(
                    "First-Run Administrator Setup",
                    "No administrator exists in this local TIBEB database yet. Create the initial administrator or continue in read-only Visitor Mode.",
                    form, buttons));
            pack();
            setResizable(false);
            setLocationRelativeTo(owner);
        }

        private void submit(AuthService authService, Consumer<String> statusSink) {
            if (!submitButton.isEnabled()) {
                return;
            }
            String username = usernameField.getText();
            String fullName = fullNameField.getText();
            char[] pw = passwordField.getPassword();
            char[] confirm = confirmField.getPassword();
            if (!Arrays.equals(pw, confirm)) {
                TibebTheme.clearChars(pw, confirm);
                UiErrorHandler.handle(this, "Administrator Setup",
                        new ValidationException("Password and confirmation password do not match."), null);
                return;
            }
            Arrays.fill(confirm, '\0');
            passwordField.setText("");
            confirmField.setText("");
            submitButton.setEnabled(false);
            char[] loginCopy = Arrays.copyOf(pw, pw.length);
            AsyncTaskRunner.run(this, "Creating initial administrator",
                    () -> {
                        try {
                            authService.createFirstAdministrator(username, fullName, pw);
                            return authService.login(username, loginCopy);
                        } finally {
                            TibebTheme.clearChars(pw, loginCopy);
                        }
                    },
                    admin -> {
                        this.authenticatedAdmin = admin;
                        dispose();
                    },
                    statusSink,
                    null,
                    () -> submitButton.setEnabled(true));
        }
    }

    public static final class AdminLoginDialog extends JDialog {
        final JTextField usernameField = new JTextField(20);
        final JPasswordField passwordField = new JPasswordField(20);
        final JButton signInButton = TibebTheme.createPrimaryButton("Sign In");
        final JButton cancelButton = TibebTheme.createSecondaryButton("Cancel");
        AdminSummary authenticatedAdmin;

        public AdminLoginDialog(Window owner, AuthService authService, Consumer<String> statusSink) {
            super(owner, "Administrator Sign In", ModalityType.APPLICATION_MODAL);
            JPanel form = new JPanel(new GridBagLayout());
            form.add(new JLabel("Username:"), labelGbc(0));
            form.add(usernameField, fieldGbc(0));
            form.add(new JLabel("Password:"), labelGbc(1));
            form.add(passwordField, fieldGbc(1));

            JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            buttons.add(cancelButton);
            buttons.add(signInButton);

            cancelButton.addActionListener(e -> dispose());
            signInButton.addActionListener(e -> submit(authService, statusSink));
            getRootPane().setDefaultButton(signInButton);

            setContentPane(createDialogShell(
                    "Administrator Sign In",
                    "Sign in to unlock Artisans, Origins, Products, Stories, Digital Identities/QR, Sales, Reports, and Backup management.",
                    form, buttons));
            pack();
            setResizable(false);
            setLocationRelativeTo(owner);
        }

        private void submit(AuthService authService, Consumer<String> statusSink) {
            if (!signInButton.isEnabled()) {
                return;
            }
            String username = usernameField.getText();
            char[] pw = passwordField.getPassword();
            passwordField.setText("");
            signInButton.setEnabled(false);
            AsyncTaskRunner.run(this, "Administrator sign in",
                    () -> {
                        try {
                            return authService.login(username, pw);
                        } finally {
                            TibebTheme.clearChars(pw);
                        }
                    },
                    admin -> {
                        this.authenticatedAdmin = admin;
                        dispose();
                    },
                    statusSink,
                    null,
                    () -> signInButton.setEnabled(true));
        }
    }

    public static final class ChangePasswordDialog extends JDialog {
        final JPasswordField currentField = new JPasswordField(22);
        final JPasswordField newField = new JPasswordField(22);
        final JPasswordField confirmField = new JPasswordField(22);
        final JButton updateButton = TibebTheme.createPrimaryButton("Update Password");
        final JButton cancelButton = TibebTheme.createSecondaryButton("Cancel");
        boolean succeeded;

        public ChangePasswordDialog(Window owner, AuthService authService,
                                    Consumer<String> statusSink, Runnable onAuthLost) {
            super(owner, "Change Administrator Password", ModalityType.APPLICATION_MODAL);
            JPanel form = new JPanel(new GridBagLayout());
            form.add(new JLabel("Current Password:"), labelGbc(0));
            form.add(currentField, fieldGbc(0));
            form.add(new JLabel("New Password (" + PasswordPolicy.MIN_LENGTH + "+ chars):"), labelGbc(1));
            form.add(newField, fieldGbc(1));
            form.add(new JLabel("Confirm New Password:"), labelGbc(2));
            form.add(confirmField, fieldGbc(2));

            JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            buttons.add(cancelButton);
            buttons.add(updateButton);

            cancelButton.addActionListener(e -> dispose());
            updateButton.addActionListener(e -> submit(authService, statusSink, onAuthLost));
            getRootPane().setDefaultButton(updateButton);

            setContentPane(createDialogShell(
                    "Change Password",
                    "Use at least " + PasswordPolicy.MIN_LENGTH
                            + " characters and avoid common words, simple sequences, or your username.",
                    form, buttons));
            pack();
            setResizable(false);
            setLocationRelativeTo(owner);
        }

        private void submit(AuthService authService, Consumer<String> statusSink, Runnable onAuthLost) {
            if (!updateButton.isEnabled()) {
                return;
            }
            char[] cur = currentField.getPassword();
            char[] next = newField.getPassword();
            char[] confirm = confirmField.getPassword();
            if (!Arrays.equals(next, confirm)) {
                TibebTheme.clearChars(cur, next, confirm);
                UiErrorHandler.handle(this, "Change Password",
                        new ValidationException("New password and confirmation do not match."), onAuthLost);
                return;
            }
            Arrays.fill(confirm, '\0');
            currentField.setText("");
            newField.setText("");
            confirmField.setText("");
            updateButton.setEnabled(false);
            AsyncTaskRunner.run(this, "Updating password",
                    () -> {
                        try {
                            authService.changePassword(cur, next);
                            return Boolean.TRUE;
                        } finally {
                            TibebTheme.clearChars(cur, next);
                        }
                    },
                    ok -> {
                        this.succeeded = true;
                        dispose();
                    },
                    statusSink,
                    onAuthLost,
                    () -> updateButton.setEnabled(true));
        }
    }
}
