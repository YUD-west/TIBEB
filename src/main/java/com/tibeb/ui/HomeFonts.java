package com.tibeb.ui;

import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.TextAttribute;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * Bundled SIL Open Font License typography for the TIBEB landing screen with OS fallbacks.
 */
final class HomeFonts {

    private HomeFonts() {
    }

    private static final FontRenderContext FRC = new FontRenderContext(
            null, RenderingHints.VALUE_TEXT_ANTIALIAS_ON, RenderingHints.VALUE_FRACTIONALMETRICS_ON);

    private static final Font SERIF = load("CormorantGaramond-SemiBold.ttf", "Georgia", Font.BOLD);
    private static final Font SERIF_I = load("CormorantGaramond-SemiBoldItalic.ttf", "Georgia", Font.BOLD | Font.ITALIC);
    private static final Font UI_REG = load("HankenGrotesk-Regular.ttf", "Segoe UI", Font.PLAIN);
    private static final Font UI_MED = load("HankenGrotesk-Medium.ttf", "Segoe UI", Font.PLAIN);
    private static final Font UI_SEMI = load("HankenGrotesk-SemiBold.ttf", "Segoe UI", Font.BOLD);
    private static final Font GEEZ = load("NotoSansEthiopic-Bold.ttf", "Nyala", Font.BOLD);

    private static Font load(String file, String fallbackFamily, int fallbackStyle) {
        try (InputStream in = HomeFonts.class.getResourceAsStream("/com/tibeb/ui/fonts/" + file)) {
            if (in != null) {
                return Font.createFont(Font.TRUETYPE_FONT, in);
            }
        } catch (Exception ignored) {
            // Fall back to system font when unavailable.
        }
        return new Font(fallbackFamily, fallbackStyle, 12);
    }

    static Font serif(float px) {
        return SERIF.deriveFont(px);
    }

    static Font serifItalic(float px) {
        return SERIF_I.deriveFont(px);
    }

    static Font regular(float px) {
        return UI_REG.deriveFont(px);
    }

    static Font medium(float px) {
        return UI_MED.deriveFont(px);
    }

    static Font semibold(float px) {
        return UI_SEMI.deriveFont(px);
    }

    static Font geez(float px) {
        return GEEZ.deriveFont(px);
    }

    static Font mono(float px) {
        return new Font(Font.MONOSPACED, Font.PLAIN, 12).deriveFont(px);
    }

    static Font tracked(Font f, float em) {
        Map<TextAttribute, Object> attrs = new HashMap<>();
        attrs.put(TextAttribute.TRACKING, em);
        return f.deriveFont(attrs);
    }

    static float width(Font f, String s) {
        return (float) f.getStringBounds(s, FRC).getWidth();
    }

    static void aa(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    }
}
