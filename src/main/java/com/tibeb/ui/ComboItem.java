package com.tibeb.ui;

/**
 * Shared typed combo box item wrapper preventing duplicated dropdown wrapper classes across panels.
 */
public record ComboItem<T>(Long id, String label, T value) {

    @Override
    public String toString() {
        return label == null ? "" : label;
    }
}
