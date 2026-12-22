package com.tibeb.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.geom.CubicCurve2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;

/**
 * Pure Java 2D kinetic Ethiopian geometric weave and Craft Provenance Motion Diagram backdrop.
 * Renders golden loom waves, drifting diamond motes, concentric orbit rings, and animated
 * Artisan -> Origin & Craft -> SHA-256 Passport -> Living Story ecosystem pulses offline.
 */
final class HomeBackdrop {

    private static final int WAVE_COUNT = 6;
    private static final float[] WAVE_AMP = {26f, 18f, 34f, 14f, 22f, 30f};
    private static final float[] WAVE_FREQ = {0.0042f, 0.0061f, 0.0033f, 0.0074f, 0.0049f, 0.0038f};
    private static final float[] WAVE_SPEED = {0.75f, -0.52f, 0.42f, 0.90f, -0.66f, 0.58f};
    private static final float[] WAVE_Y_FRAC = {0.26f, 0.38f, 0.52f, 0.63f, 0.74f, 0.85f};

    private static final int MOTE_COUNT = 22;

    private double elapsedMs;
    private boolean running = true;

    void setRunning(boolean running) {
        this.running = running;
    }

    void advance(double dtMs) {
        if (running) {
            elapsedMs += dtMs;
        }
    }

    void paint(Graphics2D g0, int w, int h, float heroRight, int hdr, int footerH) {
        if (w <= 0 || h <= 0) {
            return;
        }
        Graphics2D g = (Graphics2D) g0.create();
        HomeFonts.aa(g);
        double t = elapsedMs / 1000.0;

        // 1. Deep nocturnal forest-emerald base gradient & warm heritage ambient glow
        g.setPaint(new GradientPaint(0, 0, new Color(0x07, 0x17, 0x10),
                w, h, new Color(0x0D, 0x26, 0x1B)));
        g.fillRect(0, 0, w, h);

        float stageCx = Math.max(w * 0.68f, heroRight + 160f);
        float stageCy = hdr + (h - hdr - footerH) * 0.50f;
        float glowRadius = Math.max(320f, Math.min(w, h) * 0.62f);
        float breathe = (float) (0.85 + 0.15 * Math.sin(t * 0.9));
        g.setPaint(new RadialGradientPaint(
                stageCx, stageCy, glowRadius,
                new float[]{0f, 0.45f, 1f},
                new Color[]{
                        HomeArt.rgba(0x2D, 0x6A, 0x4F, 0.34 * breathe),
                        HomeArt.rgba(0x1B, 0x43, 0x32, 0.16 * breathe),
                        HomeArt.rgba(0x07, 0x17, 0x10, 0.0)
                }));
        g.fillRect(0, 0, w, h);

        // 2. Subtle architectural woven grid on canvas
        paintMicroGrid(g, w, h, hdr, footerH);

        // 3. Flowing Ethiopian golden & emerald loom wave strands across the backdrop
        paintLoomWaves(g, w, h, hdr, footerH, t);

        // 4. Drifting golden diamond motes
        paintGoldenMotes(g, w, h, hdr, footerH, t);

        // 5. Animated Craft Provenance Motion Diagram on the right showcase stage
        double rightSpace = w - heroRight - 72.0;
        if (rightSpace >= 320.0 && (h - hdr - footerH) >= 340) {
            paintProvenanceDiagram(g, w, h, heroRight, hdr, footerH, t, 1.0f);
        } else if (w >= 640 && (h - hdr - footerH) >= 320) {
            // Compact layout: center diagram gently at subtle background opacity behind hero text
            paintProvenanceDiagram(g, w, h, w * 0.22f, hdr, footerH, t, 0.32f);
        }

        g.dispose();
    }

    private static void paintMicroGrid(Graphics2D g, int w, int h, int hdr, int footerH) {
        int step = 48;
        int top = hdr + 14;
        int bottom = h - footerH;
        g.setStroke(new BasicStroke(1f));
        g.setColor(HomeArt.withAlpha(TibebTheme.HERITAGE_GOLD, 0.04));
        for (int x = step; x < w; x += step) {
            g.drawLine(x, top, x, bottom);
        }
        for (int y = top + step; y < bottom; y += step) {
            g.drawLine(0, y, w, y);
        }
    }

    private static void paintLoomWaves(Graphics2D g, int w, int h, int hdr, int footerH, double t) {
        int top = hdr + 16;
        int spanH = Math.max(120, h - footerH - top);
        int seg = Math.max(16, w / 48);

        for (int i = 0; i < WAVE_COUNT; i++) {
            float baseY = top + spanH * WAVE_Y_FRAC[i];
            Path2D wave = new Path2D.Float();
            for (int x = 0; x <= w + seg; x += seg) {
                double theta = x * WAVE_FREQ[i] + t * WAVE_SPEED[i] + i * 1.1;
                double y = baseY + Math.sin(theta) * WAVE_AMP[i] + Math.cos(theta * 0.55 - t * 0.4) * (WAVE_AMP[i] * 0.35);
                if (x == 0) {
                    wave.moveTo(x, y);
                } else {
                    wave.lineTo(x, y);
                }
            }
            boolean goldStrand = (i % 2 == 0);
            g.setStroke(new BasicStroke(goldStrand ? 1.4f : 1.0f));
            g.setColor(goldStrand
                    ? HomeArt.withAlpha(TibebTheme.HERITAGE_GOLD, 0.14)
                    : HomeArt.withAlpha(HomeArt.OK_GREEN, 0.11));
            g.draw(wave);
        }
    }

    private static void paintGoldenMotes(Graphics2D g, int w, int h, int hdr, int footerH, double t) {
        int top = hdr + 24;
        int spanH = Math.max(100, h - footerH - top - 16);
        for (int i = 0; i < MOTE_COUNT; i++) {
            double fracX = ((i * 0.173 + 0.07) % 0.90) + 0.05;
            double speed = 0.035 + (i % 5) * 0.012;
            double fracY = 1.0 - (((i * 0.231) + t * speed) % 1.0);
            double x = w * fracX + Math.sin(t * 0.9 + i) * 14.0;
            double y = top + spanH * fracY;
            double r = 1.6 + (i % 3) * 0.9;
            double pulse = 0.20 + 0.22 * (0.5 + 0.5 * Math.sin(t * 1.8 + i * 0.9));

            g.setColor(HomeArt.withAlpha(i % 4 == 0 ? HomeArt.GOLD_HI : TibebTheme.HERITAGE_GOLD, pulse));
            Path2D d = new Path2D.Double();
            d.moveTo(x, y - r);
            d.lineTo(x + r, y);
            d.lineTo(x, y + r);
            d.lineTo(x - r, y);
            d.closePath();
            g.fill(d);
        }
    }

    private static void paintProvenanceDiagram(Graphics2D g0, int w, int h, float leftAnchor,
                                               int hdr, int footerH, double t, float stageOpacity) {
        Graphics2D g = (Graphics2D) g0.create();
        double availLeft = leftAnchor + 36.0;
        double availRight = w - 104.0;
        double diagW = Math.min(540.0, Math.max(300.0, availRight - availLeft));
        double diagH = Math.min(470.0, Math.max(290.0, (h - hdr - footerH) * 0.72));
        double cx = availLeft + (availRight - availLeft) * 0.52;
        double cy = hdr + 14.0 + (h - hdr - footerH - 14.0) * 0.50;

        // Subtle Ge'ez ጥበብ seal & rotating orbital rings behind nodes
        double maxR = Math.min(diagW, diagH) * 0.45;
        paintOrbitHalo(g, cx, cy, maxR, t, stageOpacity);

        // Four ecosystem node centers arranged cleanly around the central hub
        double rx = diagW * 0.31;
        double ry = diagH * 0.30;
        Point2D.Double pArtisan = new Point2D.Double(cx - rx * 0.92, cy - ry * 0.85);
        Point2D.Double pOrigin = new Point2D.Double(cx + rx * 0.92, cy - ry * 0.68);
        Point2D.Double pPassport = new Point2D.Double(cx + rx * 0.82, cy + ry * 0.82);
        Point2D.Double pStory = new Point2D.Double(cx - rx * 0.95, cy + ry * 0.76);
        Point2D.Double[] loop = {pArtisan, pOrigin, pPassport, pStory};

        // Connecting curved flow paths & animated light pulses
        double flowPeriod = 6.4;
        double flowProg = (t % flowPeriod) / flowPeriod; // 0..1 around entire 4-hop cycle
        double hop = flowProg * 4.0;
        int activeEdge = (int) Math.floor(hop) % 4;
        double edgeT = hop - Math.floor(hop);

        for (int i = 0; i < 4; i++) {
            Point2D.Double a = loop[i];
            Point2D.Double b = loop[(i + 1) % 4];
            CubicCurve2D curve = connectCurve(a, b, cx, cy);

            // Base arc glow
            g.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(HomeArt.withAlpha(TibebTheme.HERITAGE_GOLD, (i == activeEdge ? 0.52 : 0.22) * stageOpacity));
            g.draw(curve);

            // Subtle dashed flow guide along arc (phase must remain non-negative for BasicStroke)
            float dashPhase = (float) (10.0 - ((Math.max(0.0, t) * 16.0) % 10.0));
            g.setStroke(new BasicStroke(1.0f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND,
                    10f, new float[]{4f, 6f}, dashPhase));
            g.setColor(HomeArt.withAlpha(HomeArt.GOLD_HI, 0.24 * stageOpacity));
            g.draw(curve);

            if (i == activeEdge) {
                Point2D.Double pulsePt = evalCubic(curve, edgeT);
                paintSignalPulse(g, pulsePt.x, pulsePt.y, stageOpacity);
            }
        }

        // Cross spokes connecting each pillar into the central TIBEB core hub
        for (Point2D.Double p : loop) {
            g.setStroke(new BasicStroke(1f));
            g.setColor(HomeArt.withAlpha(TibebTheme.HERITAGE_GOLD, 0.14 * stageOpacity));
            g.drawLine((int) Math.round(p.x), (int) Math.round(p.y), (int) Math.round(cx), (int) Math.round(cy));
        }

        // Center Core Hub Emblem
        paintCoreHub(g, cx, cy, t, stageOpacity);

        // Node arrival pulses (0..1 glow when edge completes onto node)
        int targetNode = (activeEdge + 1) % 4;
        double arrivalBoost = edgeT > 0.72 ? (edgeT - 0.72) / 0.28 : (edgeT < 0.22 ? 1.0 - edgeT / 0.22 : 0.0);

        paintEcosystemCard(g, pArtisan.x, pArtisan.y, "01 · ARTISAN", "Master Maker",
                "Guild · Loom Registry", false, (targetNode == 0 ? arrivalBoost : 0.0), stageOpacity);
        paintEcosystemCard(g, pOrigin.x, pOrigin.y, "02 · HERITAGE", "Craft Origin",
                "Region · Materials", false, (targetNode == 1 ? arrivalBoost : 0.0), stageOpacity);
        paintEcosystemCard(g, pPassport.x, pPassport.y, "03 · PASSPORT", "SHA-256 · QR",
                "9-Line Offline Proof", true, (targetNode == 2 ? arrivalBoost : 0.0), stageOpacity);
        paintEcosystemCard(g, pStory.x, pStory.y, "04 · STORY", "Living Archive",
                "Verified Story Access", false, (targetNode == 3 ? arrivalBoost : 0.0), stageOpacity);

        // Subtle caption above diagram
        if (stageOpacity > 0.6f) {
            Font capF = HomeFonts.tracked(HomeFonts.semibold(10f), 0.24f);
            g.setFont(capF);
            String cap = "OFFLINE PROVENANCE ENGINE  ·  LOCAL SQLITE VAULT";
            float cw = HomeFonts.width(capF, cap);
            g.setColor(HomeArt.withAlpha(HomeArt.GOLD_HI, 0.56 * stageOpacity));
            g.drawString(cap, (float) (cx - cw * 0.5), (float) (cy - maxR - 22.0));
        }

        g.dispose();
    }

    private static void paintOrbitHalo(Graphics2D g, double cx, double cy, double r, double t, float op) {
        // Outer dashed orbit rotating clockwise
        Graphics2D rot1 = (Graphics2D) g.create();
        rot1.translate(cx, cy);
        rot1.rotate(t * 0.09);
        rot1.setStroke(new BasicStroke(1.1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND,
                10f, new float[]{6f, 8f}, 0f));
        rot1.setColor(HomeArt.withAlpha(TibebTheme.HERITAGE_GOLD, 0.22 * op));
        rot1.draw(new Ellipse2D.Double(-r, -r, r * 2, r * 2));
        rot1.dispose();

        // Inner diamond orbit rotating counter-clockwise
        double r2 = r * 0.68;
        Graphics2D rot2 = (Graphics2D) g.create();
        rot2.translate(cx, cy);
        rot2.rotate(-t * 0.13);
        rot2.setStroke(new BasicStroke(1.0f));
        rot2.setColor(HomeArt.withAlpha(HomeArt.OK_GREEN, 0.16 * op));
        rot2.draw(new Ellipse2D.Double(-r2, -r2, r2 * 2, r2 * 2));

        // Four compass diamond ticks on inner ring
        rot2.setColor(HomeArt.withAlpha(HomeArt.GOLD_HI, 0.50 * op));
        for (int k = 0; k < 4; k++) {
            double ang = k * Math.PI * 0.5;
            double tx = Math.cos(ang) * r2;
            double ty = Math.sin(ang) * r2;
            Path2D d = new Path2D.Double();
            d.moveTo(tx, ty - 3.5);
            d.lineTo(tx + 3.5, ty);
            d.lineTo(tx, ty + 3.5);
            d.lineTo(tx - 3.5, ty);
            d.closePath();
            rot2.fill(d);
        }
        rot2.dispose();
    }

    private static void paintCoreHub(Graphics2D g, double cx, double cy, double t, float op) {
        double pulse = 0.75 + 0.25 * Math.sin(t * 2.2);
        double rad = 52.0;
        g.setPaint(new RadialGradientPaint((float) cx, (float) cy, (float) rad,
                new float[]{0f, 0.5f, 1f},
                new Color[]{
                        HomeArt.withAlpha(TibebTheme.HERITAGE_GOLD, 0.24 * pulse * op),
                        HomeArt.withAlpha(TibebTheme.DEEP_MOSS, 0.20 * op),
                        HomeArt.rgba(0, 0, 0, 0)
                }));
        g.fill(new Ellipse2D.Double(cx - rad, cy - rad, rad * 2, rad * 2));

        // Central Ethiopian Ge'ez mark + concentric shield
        Path2D shield = new Path2D.Double();
        double sr = 28.0;
        shield.moveTo(cx, cy - sr);
        shield.lineTo(cx + sr, cy);
        shield.lineTo(cx, cy + sr);
        shield.lineTo(cx - sr, cy);
        shield.closePath();
        g.setColor(HomeArt.rgba(10, 28, 19, 0.92 * op));
        g.fill(shield);
        g.setStroke(new BasicStroke(1.5f));
        g.setColor(HomeArt.withAlpha(TibebTheme.HERITAGE_GOLD, 0.85 * op));
        g.draw(shield);

        Font gf = HomeFonts.geez(17f);
        g.setFont(gf);
        FontMetrics fm = g.getFontMetrics();
        String s = "ጥበብ";
        g.setColor(HomeArt.withAlpha(TibebTheme.SOFT_GOLD, 0.92 * op));
        g.drawString(s, (float) (cx - fm.stringWidth(s) * 0.5),
                (float) (cy - fm.getHeight() * 0.5 + fm.getAscent()));
    }

    private static void paintEcosystemCard(Graphics2D g, double cx, double cy,
                                           String tag, String title, String sub,
                                           boolean isQrCard, double highlight, float op) {
        double cw = isQrCard ? 166.0 : 152.0;
        double ch = isQrCard ? 66.0 : 58.0;
        double x = cx - cw * 0.5;
        double y = cy - ch * 0.5;

        RoundRectangle2D card = new RoundRectangle2D.Double(x, y, cw, ch, 14, 14);
        if (highlight > 0.05) {
            float hr = (float) (cw * 0.65);
            g.setPaint(new RadialGradientPaint((float) cx, (float) cy, hr,
                    new float[]{0f, 1f},
                    new Color[]{HomeArt.withAlpha(HomeArt.GOLD_HI, 0.22 * highlight * op), HomeArt.rgba(0, 0, 0, 0)}));
            g.fill(new Ellipse2D.Double(cx - hr, cy - hr, hr * 2, hr * 2));
        }

        g.setColor(HomeArt.rgba(10, 29, 20, (0.86 + 0.08 * highlight) * op));
        g.fill(card);

        g.setStroke(new BasicStroke((float) (1.1 + 0.6 * highlight)));
        g.setColor(HomeArt.withAlpha(
                highlight > 0.3 ? HomeArt.GOLD_HI : TibebTheme.HERITAGE_GOLD,
                (isQrCard ? 0.68 : 0.42 + 0.40 * highlight) * op));
        g.draw(card);

        double textX = x + 12.0;
        if (isQrCard) {
            paintMiniQrMatrix(g, x + 11.0, y + (ch - 26.0) * 0.5, 26.0, op);
            textX = x + 46.0;
        }

        Font tf = HomeFonts.tracked(HomeFonts.semibold(9.5f), 0.14f);
        g.setFont(tf);
        g.setColor(HomeArt.withAlpha(HomeArt.GOLD_HI, (0.88 + 0.12 * highlight) * op));
        g.drawString(tag, (float) textX, (float) (y + 18.0));

        Font hf = HomeFonts.semibold(12.5f);
        g.setFont(hf);
        g.setColor(HomeArt.withAlpha(TibebTheme.IVORY, 0.96 * op));
        g.drawString(title, (float) textX, (float) (y + 36.0));

        Font sf = HomeFonts.regular(10.5f);
        g.setFont(sf);
        g.setColor(HomeArt.withAlpha(TibebTheme.IVORY, 0.64 * op));
        g.drawString(sub, (float) textX, (float) (y + 51.0));
    }

    private static void paintMiniQrMatrix(Graphics2D g, double x, double y, double size, float op) {
        g.setColor(HomeArt.rgba(250, 247, 240, 0.10 * op));
        g.fill(new RoundRectangle2D.Double(x - 2, y - 2, size + 4, size + 4, 6, 6));
        int[][] pattern = {
                {1, 1, 1, 0, 1},
                {1, 0, 1, 1, 0},
                {1, 1, 1, 0, 1},
                {0, 1, 0, 1, 1},
                {1, 0, 1, 1, 1}
        };
        double cell = size / 5.0;
        for (int r = 0; r < 5; r++) {
            for (int c = 0; c < 5; c++) {
                if (pattern[r][c] == 1) {
                    g.setColor(HomeArt.withAlpha(TibebTheme.SOFT_GOLD, 0.90 * op));
                    g.fillRect((int) Math.round(x + c * cell), (int) Math.round(y + r * cell),
                            Math.max(2, (int) Math.floor(cell - 0.8)),
                            Math.max(2, (int) Math.floor(cell - 0.8)));
                }
            }
        }
    }

    private static void paintSignalPulse(Graphics2D g, double x, double y, float op) {
        float rad = 16f;
        g.setPaint(new RadialGradientPaint((float) x, (float) y, rad,
                new float[]{0f, 0.45f, 1f},
                new Color[]{
                        HomeArt.withAlpha(TibebTheme.SOFT_GOLD, 0.95 * op),
                        HomeArt.withAlpha(TibebTheme.HERITAGE_GOLD, 0.45 * op),
                        HomeArt.rgba(0, 0, 0, 0)
                }));
        g.fill(new Ellipse2D.Double(x - rad, y - rad, rad * 2, rad * 2));
        g.setColor(HomeArt.withAlpha(TibebTheme.IVORY, op));
        g.fill(new Ellipse2D.Double(x - 3.0, y - 3.0, 6.0, 6.0));
    }

    private static CubicCurve2D connectCurve(Point2D.Double a, Point2D.Double b, double cx, double cy) {
        double midX = (a.x + b.x) * 0.5;
        double midY = (a.y + b.y) * 0.5;
        double ctrl1X = a.x + (midX - cx) * 0.45 + (b.x - a.x) * 0.25;
        double ctrl1Y = a.y + (midY - cy) * 0.45 + (b.y - a.y) * 0.25;
        double ctrl2X = b.x + (midX - cx) * 0.45 - (b.x - a.x) * 0.25;
        double ctrl2Y = b.y + (midY - cy) * 0.45 - (b.y - a.y) * 0.25;
        return new CubicCurve2D.Double(a.x, a.y, ctrl1X, ctrl1Y, ctrl2X, ctrl2Y, b.x, b.y);
    }

    private static Point2D.Double evalCubic(CubicCurve2D c, double t) {
        double u = 1.0 - t;
        double tt = t * t;
        double uu = u * u;
        double uuu = uu * u;
        double ttt = tt * t;
        double x = uuu * c.getX1()
                + 3 * uu * t * c.getCtrlX1()
                + 3 * u * tt * c.getCtrlX2()
                + ttt * c.getX2();
        double y = uuu * c.getY1()
                + 3 * uu * t * c.getCtrlY1()
                + 3 * u * tt * c.getCtrlY2()
                + ttt * c.getY2();
        return new Point2D.Double(x, y);
    }
}
