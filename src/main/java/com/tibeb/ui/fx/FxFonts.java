package com.tibeb.ui.fx;

import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Labeled;
import javafx.scene.control.ListCell;
import javafx.scene.control.TextInputControl;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontPosture;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

import java.io.InputStream;
import java.util.Objects;

/**
 * Loads the bundled SIL OFL typography from /com/tibeb/ui/fonts/ for JavaFX scenes and CSS,
 * and provides Ethiopic-aware rendering helpers for mixed Ge'ez + Latin strings.
 */
public final class FxFonts {

    private static volatile boolean loaded;
    private static String serifFamily = "Georgia";
    private static String uiFamily = "Segoe UI";
    private static String ethiopicFamily = "Nyala";
    private static volatile String cachedCompositeFamily;

    private FxFonts() {
    }

    public static void ensureLoaded() {
        if (loaded) {
            return;
        }
        synchronized (FxFonts.class) {
            if (loaded) {
                return;
            }
            serifFamily = loadFamily("CormorantGaramond-SemiBold.ttf", "Georgia");
            loadFamily("CormorantGaramond-SemiBoldItalic.ttf", serifFamily);
            uiFamily = loadFamily("HankenGrotesk-Regular.ttf", "Segoe UI");
            loadFamily("HankenGrotesk-Medium.ttf", uiFamily);
            loadFamily("HankenGrotesk-SemiBold.ttf", uiFamily);
            ethiopicFamily = loadFamily("NotoSansEthiopic-Bold.ttf", "Nyala");
            loaded = true;
        }
    }

    private static String loadFamily(String fileName, String fallback) {
        try (InputStream in = FxFonts.class.getResourceAsStream("/com/tibeb/ui/fonts/" + fileName)) {
            if (in != null) {
                Font f = Font.loadFont(in, 14);
                if (f != null && f.getFamily() != null && !f.getFamily().isBlank()) {
                    return f.getFamily();
                }
            }
        } catch (Exception ignored) {
            // Fall back to default system font family.
        }
        return fallback;
    }

    public static String serifFamily() {
        ensureLoaded();
        return serifFamily;
    }

    public static String uiFamily() {
        ensureLoaded();
        return uiFamily;
    }

    public static String ethiopicFamily() {
        ensureLoaded();
        return ethiopicFamily;
    }

    public static Font serif(double size) {
        return Font.font(serifFamily(), FontWeight.SEMI_BOLD, size);
    }

    public static Font serifItalic(double size) {
        return Font.font(serifFamily(), FontWeight.SEMI_BOLD, FontPosture.ITALIC, size);
    }

    public static Font ui(double size) {
        return Font.font(uiFamily(), FontWeight.NORMAL, size);
    }

    public static Font uiMedium(double size) {
        return Font.font(uiFamily(), FontWeight.MEDIUM, size);
    }

    public static Font uiSemiBold(double size) {
        return Font.font(uiFamily(), FontWeight.SEMI_BOLD, size);
    }

    public static Font ethiopic(double size) {
        return Font.font(ethiopicFamily(), FontWeight.BOLD, size);
    }

    public static String stylesheetUrl() {
        ensureLoaded();
        var url = FxFonts.class.getResource("/com/tibeb/ui/fx/tibeb.css");
        if (url == null) {
            throw new IllegalStateException("Missing /com/tibeb/ui/fx/tibeb.css stylesheet resource");
        }
        return url.toExternalForm();
    }

    public static boolean isEthiopicCodePoint(int cp) {
        return (cp >= 0x1200 && cp <= 0x137F)
                || (cp >= 0x1380 && cp <= 0x139F)
                || (cp >= 0x2D80 && cp <= 0x2DDF)
                || (cp >= 0xAB00 && cp <= 0xAB2F);
    }

    public static boolean containsEthiopic(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            if (isEthiopicCodePoint(cp)) {
                return true;
            }
            i += Character.charCount(cp);
        }
        return false;
    }

    public static String mixedFallbackFamily() {
        String existing = cachedCompositeFamily;
        if (existing != null) {
            return existing;
        }
        ensureLoaded();
        String chosen = Font.getFamilies().contains("Ebrima") ? "Ebrima" : "System";
        cachedCompositeFamily = chosen;
        return chosen;
    }

    /**
     * Switches a TextField or TextArea dynamically to an Ethiopic+Latin composite font when
     * Ge'ez characters are entered/loaded, avoiding missing-glyph boxes while keeping Hanken Grotesk
     * or monospace Consolas for purely Latin content.
     */
    public static void installEthiopicInputSupport(TextInputControl control) {
        if (control == null) {
            return;
        }
        Runnable sync = () -> {
            boolean hasEth = containsEthiopic(control.getText());
            if (hasEth) {
                if (!control.getStyleClass().contains("tibeb-ethiopic-input")) {
                    control.getStyleClass().add("tibeb-ethiopic-input");
                }
            } else {
                control.getStyleClass().remove("tibeb-ethiopic-input");
            }
        };
        control.textProperty().addListener((obs, o, n) -> sync.run());
        sync.run();
    }

    /**
     * Applies mixed Latin + Ge'ez TextFlow graphic cleanly onto a Labeled while preserving
     * Labeled.getText() intact for accessibility and tests.
     */
    public static void applyMixedText(Labeled labeled, String text, double fontSize, Color fill,
                                      boolean bold, boolean serif, boolean wrapToParent) {
        if (labeled == null) {
            return;
        }
        String safe = text == null ? "" : text;
        labeled.setText(safe);
        if (!containsEthiopic(safe)) {
            labeled.setContentDisplay(ContentDisplay.TEXT_ONLY);
            labeled.setGraphic(null);
            return;
        }
        TextFlow flow = createMixedTextFlow(safe, fontSize, fill, bold, serif);
        if (wrapToParent) {
            flow.setPrefWidth(javafx.scene.layout.Region.USE_COMPUTED_SIZE);
            labeled.widthProperty().addListener((obs, ov, nv) -> {
                double w = nv.doubleValue();
                if (w > 40) {
                    flow.setMaxWidth(w - 4);
                    flow.setPrefWidth(w - 4);
                }
            });
            if (labeled.getWidth() > 40) {
                flow.setMaxWidth(labeled.getWidth() - 4);
                flow.setPrefWidth(labeled.getWidth() - 4);
            }
        }
        labeled.setGraphic(flow);
        labeled.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
    }

    public static TextFlow createMixedTextFlow(String text, double fontSize, Color fill,
                                               boolean bold, boolean serif) {
        TextFlow flow = new TextFlow();
        if (text == null || text.isEmpty()) {
            return flow;
        }
        Font latinFont = serif
                ? serif(fontSize)
                : (bold ? uiSemiBold(fontSize) : ui(fontSize));
        double geezSize = fontSize <= 13.0
                ? Math.max(10.0, fontSize - 2.0)
                : Math.max(11.0, fontSize - 1.0);
        Font geezFont = ethiopic(geezSize);
        Color ink = fill != null ? fill : Color.web("#3B2218");

        StringBuilder run = new StringBuilder();
        boolean currentEth = false;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            boolean eth = isEthiopicCodePoint(cp);
            if (run.length() > 0 && eth != currentEth) {
                flow.getChildren().add(buildSpan(run.toString(), currentEth ? geezFont : latinFont, ink));
                run.setLength(0);
            }
            currentEth = eth;
            run.appendCodePoint(cp);
            i += Character.charCount(cp);
        }
        if (run.length() > 0) {
            flow.getChildren().add(buildSpan(run.toString(), currentEth ? geezFont : latinFont, ink));
        }
        return flow;
    }

    private static Text buildSpan(String s, Font font, Color ink) {
        Text t = new Text(s);
        t.setFont(font);
        t.setFill(ink);
        return t;
    }

    public static <T> void installMixedComboCells(ComboBox<T> combo) {
        if (combo == null) {
            return;
        }
        combo.setCellFactory(lv -> createMixedListCell());
        combo.setButtonCell(createMixedButtonCell());
    }

    public static <T> ListCell<T> createMixedButtonCell() {
        return new ListCell<>() {
            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(null);
                setContentDisplay(ContentDisplay.TEXT_ONLY);
                if (empty || item == null) {
                    setText(null);
                } else {
                    String s = Objects.toString(item, "");
                    setText(s);
                    setFont(containsEthiopic(s) ? Font.font(mixedFallbackFamily(), 13.0) : ui(13.0));
                }
            }
        };
    }

    public static <T> ListCell<T> createMixedListCell() {
        return new ListCell<>() {
            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                    setContentDisplay(ContentDisplay.TEXT_ONLY);
                } else {
                    String s = Objects.toString(item, "");
                    if (containsEthiopic(s)) {
                        Color ink = isSelected() ? Color.web("#1F120C") : Color.web("#3B2218");
                        setGraphic(createMixedTextFlow(s, 13.0, ink, false, false));
                        setText(s);
                        setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
                    } else {
                        setGraphic(null);
                        setText(s);
                        setContentDisplay(ContentDisplay.TEXT_ONLY);
                    }
                }
            }
        };
    }
}
