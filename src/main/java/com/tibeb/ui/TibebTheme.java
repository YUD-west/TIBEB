package com.tibeb.ui;

import com.formdev.flatlaf.FlatLightLaf;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.Insets;

/**
 * Shared TIBEB visual theme (FlatLaf 3.8 + Forest Green, Heritage Gold, Ivory palette)
 * and reusable Swing component factory helpers.
 */
public final class TibebTheme {

    public static final Color FOREST_GREEN = new Color(0x1B, 0x43, 0x32);
    public static final Color DEEP_MOSS = new Color(0x2D, 0x6A, 0x4F);
    public static final Color HERITAGE_GOLD = new Color(0xC9, 0xA2, 0x27);
    public static final Color SOFT_GOLD = new Color(0xF3, 0xE7, 0xC3);
    public static final Color IVORY = new Color(0xFA, 0xF7, 0xF0);
    public static final Color WARM_PARCHMENT = new Color(0xF2, 0xEC, 0xE0);
    public static final Color CHARCOAL_INK = new Color(0x1F, 0x24, 0x21);
    public static final Color MUTED_SLATE = new Color(0x5C, 0x64, 0x5E);
    public static final Color ALERT_CRIMSON = new Color(0x9B, 0x22, 0x26);
    public static final Color CRIMSON_TINT = new Color(0xF9, 0xE6, 0xE7);
    public static final Color MOSS_TINT = new Color(0xE6, 0xF3, 0xEC);
    public static final Color BORDER_SAND = new Color(0xDC, 0xD3, 0xC1);
    public static final Color CARD_WHITE = new Color(0xFF, 0xFD, 0xF8);

    public static final Font FONT_TITLE = new Font("Segoe UI", Font.BOLD, 20);
    public static final Font FONT_SECTION = new Font("Segoe UI", Font.BOLD, 14);
    public static final Font FONT_BODY = new Font("Segoe UI", Font.PLAIN, 13);
    public static final Font FONT_BOLD = new Font("Segoe UI", Font.BOLD, 13);
    public static final Font FONT_SMALL = new Font("Segoe UI", Font.PLAIN, 12);
    public static final Font FONT_MONO = new Font("Consolas", Font.PLAIN, 12);

    private static volatile boolean installed;

    private TibebTheme() {
    }

    public static void install() {
        if (installed) {
            return;
        }
        synchronized (TibebTheme.class) {
            if (installed) {
                return;
            }
            System.setProperty("flatlaf.useNativeLibrary", "false");
            FlatLightLaf.setup();
            UIManager.put("defaultFont", FONT_BODY);
            UIManager.put("Panel.background", IVORY);
            UIManager.put("ScrollPane.background", IVORY);
            UIManager.put("Viewport.background", CARD_WHITE);
            UIManager.put("TextField.background", Color.WHITE);
            UIManager.put("TextArea.background", Color.WHITE);
            UIManager.put("ComboBox.background", Color.WHITE);
            UIManager.put("PasswordField.background", Color.WHITE);
            UIManager.put("Component.focusColor", HERITAGE_GOLD);
            UIManager.put("Component.focusedBorderColor", FOREST_GREEN);
            UIManager.put("Component.borderColor", BORDER_SAND);
            UIManager.put("Component.arc", 8);
            UIManager.put("Button.arc", 8);
            UIManager.put("TextComponent.arc", 8);
            UIManager.put("Table.background", CARD_WHITE);
            UIManager.put("Table.alternateRowColor", IVORY);
            UIManager.put("Table.selectionBackground", SOFT_GOLD);
            UIManager.put("Table.selectionForeground", CHARCOAL_INK);
            UIManager.put("TableHeader.background", WARM_PARCHMENT);
            UIManager.put("TableHeader.foreground", FOREST_GREEN);
            UIManager.put("TableHeader.font", FONT_BOLD);
            UIManager.put("TabbedPane.selectedBackground", SOFT_GOLD);
            UIManager.put("TabbedPane.underlineColor", HERITAGE_GOLD);
            UIManager.put("OptionPane.background", IVORY);
            installed = true;
        }
    }

    public static Border createCardBorder() {
        return BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_SAND, 1),
                BorderFactory.createEmptyBorder(12, 14, 12, 14));
    }

    public static JPanel createCardPanel(String title) {
        JPanel card = new JPanel(new BorderLayout(0, 8));
        card.setBackground(CARD_WHITE);
        card.setBorder(createCardBorder());
        if (title != null && !title.isBlank()) {
            JLabel header = new JLabel(title);
            header.setFont(FONT_SECTION);
            header.setForeground(FOREST_GREEN);
            header.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER_SAND));
            card.add(header, BorderLayout.NORTH);
        }
        return card;
    }

    public static JButton createPrimaryButton(String text) {
        JButton btn = new JButton(text);
        btn.setFont(FONT_BOLD);
        btn.setBackground(FOREST_GREEN);
        btn.setForeground(IVORY);
        btn.setFocusPainted(false);
        btn.setMargin(new Insets(6, 14, 6, 14));
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return btn;
    }

    public static JButton createGoldButton(String text) {
        JButton btn = new JButton(text);
        btn.setFont(FONT_BOLD);
        btn.setBackground(HERITAGE_GOLD);
        btn.setForeground(CHARCOAL_INK);
        btn.setFocusPainted(false);
        btn.setMargin(new Insets(6, 14, 6, 14));
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return btn;
    }

    public static JButton createSecondaryButton(String text) {
        JButton btn = new JButton(text);
        btn.setFont(FONT_BODY);
        btn.setBackground(WARM_PARCHMENT);
        btn.setForeground(CHARCOAL_INK);
        btn.setFocusPainted(false);
        btn.setMargin(new Insets(6, 12, 6, 12));
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return btn;
    }

    public static JButton createDangerButton(String text) {
        JButton btn = new JButton(text);
        btn.setFont(FONT_BOLD);
        btn.setBackground(ALERT_CRIMSON);
        btn.setForeground(IVORY);
        btn.setFocusPainted(false);
        btn.setMargin(new Insets(6, 12, 6, 12));
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return btn;
    }

    public static void styleTable(JTable table) {
        table.setRowHeight(28);
        table.setFont(FONT_BODY);
        table.setForeground(CHARCOAL_INK);
        table.setGridColor(BORDER_SAND);
        table.setShowHorizontalLines(true);
        table.setShowVerticalLines(false);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        table.getTableHeader().setReorderingAllowed(false);
    }

    public static JScrollPane wrapScroll(JComponent component) {
        JScrollPane sp = new JScrollPane(component);
        sp.setBorder(BorderFactory.createLineBorder(BORDER_SAND, 1));
        sp.getVerticalScrollBar().setUnitIncrement(16);
        return sp;
    }

    public static JLabel createScreenTitle(String title, String subtitle) {
        JLabel label = new JLabel(
                "<html><b>" + escapeHtml(title) + "</b>"
                        + (subtitle == null || subtitle.isBlank()
                        ? ""
                        : " &nbsp;<span style='color:#5C645E;font-weight:normal;font-size:11px;'>"
                        + escapeHtml(subtitle) + "</span>")
                        + "</html>");
        label.setFont(FONT_TITLE);
        label.setForeground(FOREST_GREEN);
        return label;
    }

    public static java.time.LocalDate parseIsoDate(String text, String fieldLabel) {
        String trimmed = text == null ? "" : text.trim();
        if (trimmed.isEmpty()) {
            throw new com.tibeb.domain.ValidationException(fieldLabel + " is required (YYYY-MM-DD).");
        }
        try {
            return java.time.LocalDate.parse(trimmed);
        } catch (java.time.format.DateTimeParseException ex) {
            throw new com.tibeb.domain.ValidationException(
                    fieldLabel + " must use YYYY-MM-DD format: " + trimmed);
        }
    }

    public static void clearChars(char[]... arrays) {
        if (arrays == null) {
            return;
        }
        for (char[] arr : arrays) {
            if (arr != null) {
                java.util.Arrays.fill(arr, '\0');
            }
        }
    }

    public static String escapeHtml(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    /**
     * Highlights status strings semantically across catalogue, ledger, QR, and admin tables.
     */
    public static final class StatusBadgeRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            JLabel label = (JLabel) super.getTableCellRendererComponent(
                    table, value, isSelected, hasFocus, row, column);
            label.setHorizontalAlignment(SwingConstants.CENTER);
            label.setFont(FONT_BOLD);
            String text = value == null ? "" : value.toString().trim().toUpperCase();
            if (isSelected) {
                return label;
            }
            if (text.contains("ACTIVE") || text.contains("RECORDED") || text.contains("CURRENT")) {
                label.setBackground(MOSS_TINT);
                label.setForeground(DEEP_MOSS);
            } else if (text.contains("REVOKED") || text.contains("ARCHIVED")
                    || text.contains("VOIDED") || text.contains("INACTIVE")) {
                label.setBackground(CRIMSON_TINT);
                label.setForeground(ALERT_CRIMSON);
            } else if (text.contains("STALE") || text.contains("UNAVAILABLE") || text.contains("NONE")) {
                label.setBackground(SOFT_GOLD);
                label.setForeground(CHARCOAL_INK);
            } else {
                label.setBackground(row % 2 == 0 ? CARD_WHITE : IVORY);
                label.setForeground(CHARCOAL_INK);
            }
            return label;
        }
    }
}
