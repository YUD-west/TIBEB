package com.tibeb.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;

/**
 * Vector Java 2D artwork for the landing header emblem, woven diamond trim, and flag stripe.
 */
final class HomeArt {

    static final Color DEEP_NIGHT = new Color(0x0D, 0x1F, 0x18);
    static final Color GOLD_HI = new Color(0xE2, 0xBE, 0x4A);
    static final Color TERRA = new Color(0xA6, 0x5E, 0x3A);
    static final Color OK_GREEN = new Color(0x7B, 0xD1, 0x8F);
    static final Color INK_DARK = new Color(0x17, 0x19, 0x0F);

    private HomeArt() {
    }

    static Color withAlpha(Color c, double alpha) {
        int al = (int) Math.round(Math.max(0.0, Math.min(1.0, alpha)) * 255.0);
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), al);
    }

    static Color rgba(int r, int g, int b, double alpha) {
        return withAlpha(new Color(r, g, b), alpha);
    }

    static Color mix(Color a, Color b, float t) {
        return new Color(
                Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
                Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t),
                Math.round(a.getAlpha() + (b.getAlpha() - a.getAlpha()) * t));
    }

    private static Path2D diamond(double cx, double cy, double r) {
        Path2D p = new Path2D.Double();
        p.moveTo(cx, cy - r);
        p.lineTo(cx + r, cy);
        p.lineTo(cx, cy + r);
        p.lineTo(cx - r, cy);
        p.closePath();
        return p;
    }

    static void paintMark(Graphics2D g0, double x, double y, double size) {
        Graphics2D g = (Graphics2D) g0.create();
        HomeFonts.aa(g);
        g.translate(x, y);
        double k = size / 48.0;
        g.scale(k, k);
        g.setStroke(new BasicStroke(1.7f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(0x14, 0x35, 0x28));
        g.fill(diamond(24, 24, 21));
        g.setColor(TibebTheme.HERITAGE_GOLD);
        g.draw(diamond(24, 24, 21));
        g.draw(diamond(24, 24, 13));
        g.setColor(GOLD_HI);
        g.fill(diamond(24, 24, 7));
        g.dispose();
    }

    static void paintTrim(Graphics2D g0, int x, int y, int w, int h) {
        Graphics2D g = (Graphics2D) g0.create();
        HomeFonts.aa(g);
        g.setClip(x, y, w, h);
        g.setColor(TibebTheme.FOREST_GREEN);
        g.fillRect(x, y, w, h);
        double k = h / 10.0;
        double cell = 20 * k;
        for (double cx = x; cx < x + w; cx += cell) {
            Graphics2D c = (Graphics2D) g.create();
            c.translate(cx, y);
            c.scale(k, k);
            c.setColor(TibebTheme.HERITAGE_GOLD);
            c.setStroke(new BasicStroke(1f));
            c.draw(diamond(10, 5, 4.2));
            c.fill(diamond(10, 5, 1.8));
            c.setStroke(new BasicStroke(0.8f));
            c.drawLine(0, 5, 3, 5);
            c.drawLine(17, 5, 20, 5);
            c.dispose();
        }
        g.dispose();
    }

    static void paintSideTrim(Graphics2D g0, int x, int y, int w, int h, boolean leftSide) {
        if (w <= 0 || h <= 0) {
            return;
        }
        Graphics2D g = (Graphics2D) g0.create();
        HomeFonts.aa(g);
        g.setClip(x, y, w, h);

        // Translucent dark-emerald cloth band
        g.setColor(rgba(7, 20, 14, 0.84));
        g.fillRect(x, y, w, h);

        // Inner and outer hairline borders
        int innerEdgeX = leftSide ? x + w - 1 : x;
        int outerEdgeX = leftSide ? x + 2 : x + w - 3;
        g.setColor(withAlpha(TibebTheme.HERITAGE_GOLD, 0.34));
        g.drawLine(innerEdgeX, y, innerEdgeX, y + h);
        g.setColor(withAlpha(TibebTheme.DEEP_MOSS, 0.65));
        g.drawLine(outerEdgeX, y, outerEdgeX, y + h);

        // Repeating vertical Ethiopian tibeb diamond & cross-stitch column
        double cx = x + w * 0.5;
        double cellH = Math.max(40.0, w * 0.82);
        double rOuter = Math.min(w * 0.32, cellH * 0.36);
        double rInner = rOuter * 0.52;

        for (double cy = y + cellH * 0.5; cy < y + h + cellH; cy += cellH) {
            // Subtle crimson-gold thread backplate inside diamond
            g.setColor(rgba(139, 38, 53, 0.24));
            g.fill(diamond(cx, cy, rOuter * 0.86));

            // Outer & inner woven gold diamonds
            g.setStroke(new BasicStroke(1.25f));
            g.setColor(withAlpha(TibebTheme.HERITAGE_GOLD, 0.55));
            g.draw(diamond(cx, cy, rOuter));

            g.setStroke(new BasicStroke(1.0f));
            g.setColor(withAlpha(GOLD_HI, 0.42));
            g.draw(diamond(cx, cy, rInner));

            // Center gold stud
            g.setColor(withAlpha(GOLD_HI, 0.72));
            g.fill(diamond(cx, cy, rOuter * 0.18));

            // Fine emerald warp stitch links above/below diamond
            double halfBridge = cellH * 0.5 - rOuter;
            if (halfBridge > 3.0) {
                g.setColor(withAlpha(TibebTheme.HERITAGE_GOLD, 0.26));
                g.drawLine((int) Math.round(cx), (int) Math.round(cy - rOuter - 2),
                        (int) Math.round(cx), (int) Math.round(cy - rOuter - halfBridge));
                g.fillOval((int) Math.round(cx - 1.5), (int) Math.round(cy - cellH * 0.5 - 1.5), 3, 3);
            }

            // Delicate lateral weave ticks
            g.setColor(withAlpha(TibebTheme.DEEP_MOSS, 0.85));
            double tickX1 = x + 6;
            double tickX2 = x + w - 6;
            g.drawLine((int) Math.round(tickX1), (int) Math.round(cy), (int) Math.round(cx - rOuter - 3), (int) Math.round(cy));
            g.drawLine((int) Math.round(cx + rOuter + 3), (int) Math.round(cy), (int) Math.round(tickX2), (int) Math.round(cy));
        }
        g.dispose();
    }

    static void paintTibebCornerFrame(Graphics2D g0, int x, int y, int w, int h) {
        if (w <= 120 || h <= 120) {
            return;
        }
        Graphics2D g = (Graphics2D) g0.create();
        HomeFonts.aa(g);

        double c = Math.max(44.0, Math.min(64.0, w * 0.048));
        double inset = c * 0.15625; // Matches 10px at 64px corner scale
        g.setStroke(new BasicStroke(1.0f));
        g.setColor(withAlpha(TibebTheme.HERITAGE_GOLD, 0.70));
        g.draw(new java.awt.geom.Rectangle2D.Double(x + inset, y + inset, w - 2 * inset, h - 2 * inset));

        // 4 mirrored Ethiopian tibeb corner ornaments (diamond medallion + terracotta center + sawtooth runs)
        paintCornerOrnament(g, x, y, c, 1.0, 1.0);
        paintCornerOrnament(g, x + w, y, c, -1.0, 1.0);
        paintCornerOrnament(g, x, y + h, c, 1.0, -1.0);
        paintCornerOrnament(g, x + w, y + h, c, -1.0, -1.0);

        g.dispose();
    }

    private static void paintCornerOrnament(Graphics2D g0, double originX, double originY,
                                            double size, double sx, double sy) {
        Graphics2D g = (Graphics2D) g0.create();
        g.translate(originX, originY);
        double k = size / 64.0;
        g.scale(sx * k, sy * k);

        // Horizontal and vertical sawtooth zigzag stitch runs
        Path2D horiz = new Path2D.Double();
        horiz.moveTo(26, 10);
        for (int i = 0; i < 4; i++) {
            double bx = 26 + i * 8;
            horiz.lineTo(bx + 4, 16);
            horiz.lineTo(bx + 8, 10);
        }
        Path2D vert = new Path2D.Double();
        vert.moveTo(10, 26);
        for (int i = 0; i < 4; i++) {
            double by = 26 + i * 8;
            vert.lineTo(16, by + 4);
            vert.lineTo(10, by + 8);
        }
        g.setStroke(new BasicStroke(1.05f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(withAlpha(TibebTheme.HERITAGE_GOLD, 0.92));
        g.draw(horiz);
        g.draw(vert);

        // Corner diamond medallion (#0D1F18 fill, gold stroke, nested diamond, terracotta dot)
        Path2D outer = diamond(10, 10, 9);
        g.setColor(DEEP_NIGHT);
        g.fill(outer);
        g.setColor(TibebTheme.HERITAGE_GOLD);
        g.draw(outer);
        g.draw(diamond(10, 10, 5));

        g.setColor(TERRA);
        g.fill(new java.awt.geom.Ellipse2D.Double(10 - 1.4, 10 - 1.4, 2.8, 2.8));
        g.dispose();
    }

    static void paintFlag(Graphics2D g, int x, int y, int w, int h) {
        int t = Math.round(w / 3f);
        g.setColor(new Color(0x07, 0x89, 0x30));
        g.fillRect(x, y, t, h);
        g.setColor(new Color(0xFC, 0xDD, 0x09));
        g.fillRect(x + t, y, t, h);
        g.setColor(new Color(0xDA, 0x12, 0x1A));
        g.fillRect(x + 2 * t, y, w - 2 * t, h);
    }
}
