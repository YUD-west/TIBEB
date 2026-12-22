package com.tibeb.ui;

import com.tibeb.domain.AuthorizationException;
import com.tibeb.domain.DuplicateOrConflictException;
import com.tibeb.domain.PersistenceException;
import com.tibeb.domain.ValidationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.JOptionPane;
import java.awt.Component;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;

/**
 * Centralized UI error mapper logging failures via SLF4J/Logback and presenting explicit dialogs.
 */
public final class UiErrorHandler {

    private static final Logger LOG = LoggerFactory.getLogger(UiErrorHandler.class);

    private UiErrorHandler() {
    }

    public static void handle(Component parent, String actionLabel, Throwable throwable, Runnable onAuthLost) {
        Throwable root = unwrap(throwable);
        String action = (actionLabel == null || actionLabel.isBlank()) ? "Operation" : actionLabel;
        if (root instanceof AuthorizationException) {
            LOG.warn("{} blocked by authorization: {}", action, root.getMessage());
            if (onAuthLost != null) {
                onAuthLost.run();
            }
            JOptionPane.showMessageDialog(parent, root.getMessage(),
                    "Administrator Authorization Required", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (root instanceof ValidationException) {
            LOG.warn("{} validation error: {}", action, root.getMessage());
            JOptionPane.showMessageDialog(parent, root.getMessage(),
                    "Validation Error — " + action, JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (root instanceof DuplicateOrConflictException) {
            LOG.warn("{} conflict: {}", action, root.getMessage());
            JOptionPane.showMessageDialog(parent, root.getMessage(),
                    "Business Rule / Conflict — " + action, JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (root instanceof PersistenceException) {
            LOG.error("{} persistence failure", action, root);
            JOptionPane.showMessageDialog(parent, root.getMessage(),
                    "Database / File Error — " + action, JOptionPane.ERROR_MESSAGE);
            return;
        }
        LOG.error("{} unexpected failure", action, root);
        String msg = root.getMessage() != null && !root.getMessage().isBlank()
                ? root.getMessage()
                : root.getClass().getSimpleName();
        JOptionPane.showMessageDialog(parent,
                "Unexpected error during " + action + ":\n" + msg,
                "Unexpected Application Error", JOptionPane.ERROR_MESSAGE);
    }

    public static Throwable unwrap(Throwable throwable) {
        Throwable cur = throwable;
        while ((cur instanceof ExecutionException || cur instanceof CompletionException)
                && cur.getCause() != null) {
            cur = cur.getCause();
        }
        return cur == null ? new IllegalStateException("Unknown error") : cur;
    }
}
