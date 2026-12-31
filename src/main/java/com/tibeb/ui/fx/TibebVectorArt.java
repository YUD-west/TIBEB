package com.tibeb.ui.fx;

import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;

import java.io.InputStream;
import java.util.Locale;

/**
 * Official TIBEB logo node and JavaFX Canvas Ethiopian craft artwork:
 * bundled official emblem (/assets/tibeb-mark.png), diamond tibeb border,
 * mesob basket, jebena pottery, netela weaving, and woodwork.
 */
public final class TibebVectorArt {

    private static final String OFFICIAL_MARK_RESOURCE = "/assets/tibeb-mark.png";
    private static final Color C_HEADER = Color.web("#1F120C");
    private static final Color C_SIDEBAR = Color.web("#3B2218");
    private static final Color C_PAGE = Color.web("#FBF4E8");
    private static final Color C_CREAM = Color.web("#F6EBD7");
    private static final Color C_RED = Color.web("#A8321F");
    private static final Color C_GOLD = Color.web("#E0A12E");
    private static final Color C_GREEN = Color.web("#3F6A3A");
    private static final Color C_MUTED = Color.web("#6B574A");

    private static volatile Image cachedBrandMark;
    private static volatile boolean brandMarkLookupDone;

    private TibebVectorArt() {
    }

    private static Image loadBrandMarkImage() {
        if (!brandMarkLookupDone) {
            synchronized (TibebVectorArt.class) {
                if (!brandMarkLookupDone) {
                    try (InputStream in = TibebVectorArt.class.getResourceAsStream(OFFICIAL_MARK_RESOURCE)) {
                        if (in != null) {
                            Image img = new Image(in);
                            if (!img.isError() && img.getWidth() > 0) {
                                cachedBrandMark = img;
                            }
                        }
                    } catch (Exception ignored) {
                        cachedBrandMark = null;
                    } finally {
                        brandMarkLookupDone = true;
                    }
                }
            }
        }
        return cachedBrandMark;
    }

    public static Node brandMark(double size) {
        Image img = loadBrandMarkImage();
        if (img != null) {
            ImageView view = new ImageView(img);
            view.setFitWidth(size);
            view.setFitHeight(size);
            view.setPreserveRatio(true);
            view.setSmooth(true);
            return view;
        }
        return brandEmblem(size);
    }

    public static Canvas brandEmblem(double size) {
        Canvas canvas = new Canvas(size, size);
        GraphicsContext gc = canvas.getGraphicsContext2D();
        Image img = loadBrandMarkImage();
        if (img != null) {
            gc.drawImage(img, 0, 0, size, size);
            return canvas;
        }
        double cx = size * 0.5;
        double cy = size * 0.5;
        double rOuter = size * 0.44;
        double rMid = size * 0.30;
        double rInner = size * 0.14;

        gc.setFill(C_HEADER);
        fillDiamond(gc, cx, cy, rOuter);
        gc.setStroke(C_GOLD);
        gc.setLineWidth(Math.max(1.4, size / 24.0));
        strokeDiamond(gc, cx, cy, rOuter);

        gc.setStroke(C_RED);
        gc.setLineWidth(Math.max(1.2, size / 28.0));
        strokeDiamond(gc, cx, cy, rMid);

        gc.setFill(C_GOLD);
        fillDiamond(gc, cx, cy, rInner);
        return canvas;
    }

    /**
     * Full-width responsive diamond Ethiopian tibeb border band.
     */
    public static Pane tibebBorder(double height) {
        double h = Math.max(8, height);
        Pane container = new Pane();
        container.setMinHeight(h);
        container.setPrefHeight(h);
        container.setMaxHeight(h);

        Canvas canvas = new Canvas(400, h);
        container.getChildren().add(canvas);
        canvas.widthProperty().bind(container.widthProperty());
        container.widthProperty().addListener((obs, oldV, newV) -> paintBorder(canvas, newV.doubleValue(), h));
        paintBorder(canvas, 400, h);
        return container;
    }

    private static void paintBorder(Canvas canvas, double w, double h) {
        if (w <= 0 || h <= 0) {
            return;
        }
        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.setFill(C_HEADER);
        gc.fillRect(0, 0, w, h);

        // Top and bottom gold woven threads
        gc.setFill(C_GOLD);
        gc.fillRect(0, 0, w, 1.2);
        gc.fillRect(0, h - 1.2, w, 1.2);

        Color[] accents = {C_RED, C_GOLD, C_GREEN, C_GOLD};
        double step = Math.max(14, h * 1.45);
        double cy = h * 0.5;
        double ry = Math.max(2.6, (h - 4) * 0.40);
        double rx = step * 0.36;

        int index = 0;
        for (double cx = step * 0.5; cx < w + step; cx += step) {
            Color c = accents[index % accents.length];
            gc.setFill(c);
            fillDiamond(gc, cx, cy, rx, ry);

            gc.setFill(C_CREAM);
            fillDiamond(gc, cx, cy, rx * 0.40, ry * 0.40);

            gc.setFill(C_SIDEBAR);
            fillDiamond(gc, cx, cy, rx * 0.16, ry * 0.16);
            index++;
        }
    }

    public static Canvas mesobBasket(double width, double height, boolean muted) {
        Canvas canvas = new Canvas(width, height);
        GraphicsContext gc = canvas.getGraphicsContext2D();
        double cx = width * 0.5;
        double topY = height * 0.12;
        double lidBaseY = height * 0.50;
        double waistY = height * 0.66;
        double footY = height * 0.88;
        double maxR = Math.min(width, height) * 0.36;

        Color ink = muted ? C_MUTED.deriveColor(0, 0.5, 1.0, 0.35) : C_SIDEBAR;
        Color red = muted ? C_RED.deriveColor(0, 0.3, 1.0, 0.25) : C_RED;
        Color gold = muted ? C_GOLD.deriveColor(0, 0.3, 1.0, 0.35) : C_GOLD;
        Color green = muted ? C_GREEN.deriveColor(0, 0.3, 1.0, 0.25) : C_GREEN;
        Color cream = muted ? C_CREAM.deriveColor(0, 1.0, 1.0, 0.55) : C_CREAM;

        // Conical lid
        gc.setFill(cream);
        gc.fillPolygon(new double[]{cx, cx - maxR, cx + maxR}, new double[]{topY, lidBaseY, lidBaseY}, 3);
        gc.setStroke(ink);
        gc.setLineWidth(1.5);
        gc.strokePolygon(new double[]{cx, cx - maxR, cx + maxR}, new double[]{topY, lidBaseY, lidBaseY}, 3);

        // Woven bands on lid
        paintBasketBand(gc, cx, topY, lidBaseY, maxR, 0.34, 0.48, red);
        paintBasketBand(gc, cx, topY, lidBaseY, maxR, 0.54, 0.68, gold);
        paintBasketBand(gc, cx, topY, lidBaseY, maxR, 0.74, 0.88, green);

        // Finial tip
        gc.setFill(gold);
        fillDiamond(gc, cx, topY, 5, 5);

        // Bowl + Hourglass base
        gc.setFill(cream);
        gc.fillPolygon(
                new double[]{cx - maxR * 0.88, cx + maxR * 0.88, cx + maxR * 0.30, cx - maxR * 0.30},
                new double[]{lidBaseY, lidBaseY, waistY, waistY}, 4);
        gc.setStroke(ink);
        gc.strokePolygon(
                new double[]{cx - maxR * 0.88, cx + maxR * 0.88, cx + maxR * 0.30, cx - maxR * 0.30},
                new double[]{lidBaseY, lidBaseY, waistY, waistY}, 4);

        gc.setFill(cream);
        gc.fillPolygon(
                new double[]{cx - maxR * 0.30, cx + maxR * 0.30, cx + maxR * 0.64, cx - maxR * 0.64},
                new double[]{waistY, waistY, footY, footY}, 4);
        gc.setStroke(ink);
        gc.strokePolygon(
                new double[]{cx - maxR * 0.30, cx + maxR * 0.30, cx + maxR * 0.64, cx - maxR * 0.64},
                new double[]{waistY, waistY, footY, footY}, 4);

        // Diamond accents around bowl band
        double midY = (lidBaseY + waistY) * 0.5;
        double span = maxR * 0.62;
        for (int i = -2; i <= 2; i++) {
            gc.setFill(i % 2 == 0 ? red : green);
            fillDiamond(gc, cx + i * (span / 2.6), midY, 4.5, 4.5);
        }
        return canvas;
    }

    private static void paintBasketBand(GraphicsContext gc, double cx, double topY, double baseY,
                                        double maxR, double t1, double t2, Color color) {
        double y1 = topY + (baseY - topY) * t1;
        double y2 = topY + (baseY - topY) * t2;
        double r1 = maxR * t1;
        double r2 = maxR * t2;
        gc.setFill(color);
        gc.fillPolygon(new double[]{cx - r1, cx + r1, cx + r2, cx - r2}, new double[]{y1, y1, y2, y2}, 4);
    }

    public static Canvas jebenaPot(double width, double height, boolean muted) {
        Canvas canvas = new Canvas(width, height);
        GraphicsContext gc = canvas.getGraphicsContext2D();
        double cx = width * 0.5;
        double r = Math.min(width, height) * 0.24;
        double bodyCy = height * 0.64;

        Color clay = muted ? C_RED.deriveColor(0, 0.3, 1.0, 0.28) : Color.web("#7B2A1A");
        Color ink = muted ? C_MUTED.deriveColor(0, 0.5, 1.0, 0.35) : C_HEADER;
        Color gold = muted ? C_GOLD.deriveColor(0, 0.3, 1.0, 0.35) : C_GOLD;

        // Straw woven ring stand
        gc.setFill(gold);
        gc.fillRoundRect(cx - r * 0.62, bodyCy + r * 0.78, r * 1.24, r * 0.30, 6, 6);
        gc.setStroke(ink);
        gc.setLineWidth(1.4);
        gc.strokeRoundRect(cx - r * 0.62, bodyCy + r * 0.78, r * 1.24, r * 0.30, 6, 6);

        // Spout and handle
        gc.setStroke(clay);
        gc.setLineCap(StrokeLineCap.ROUND);
        gc.setLineJoin(StrokeLineJoin.ROUND);
        gc.setLineWidth(Math.max(4.0, r * 0.20));
        gc.strokeLine(cx - r * 0.72, bodyCy - r * 0.20, cx - r * 1.25, bodyCy - r * 0.95);
        gc.setStroke(ink);
        gc.setLineWidth(Math.max(3.5, r * 0.16));
        gc.strokeArc(cx + r * 0.30, bodyCy - r * 1.10, r * 0.95, r * 1.20, -80, 175, javafx.scene.shape.ArcType.OPEN);

        // Neck
        double neckW = r * 0.34;
        double neckTop = bodyCy - r * 1.68;
        gc.setFill(clay);
        gc.fillRect(cx - neckW * 0.5, neckTop, neckW, r * 0.95);
        gc.setStroke(ink);
        gc.setLineWidth(1.5);
        gc.strokeRect(cx - neckW * 0.5, neckTop, neckW, r * 0.95);

        // Clay finial stopper + rim ribs
        gc.setFill(gold);
        gc.fillOval(cx - neckW * 0.65, neckTop - neckW * 0.40, neckW * 1.30, neckW * 0.60);
        gc.setStroke(ink);
        gc.strokeOval(cx - neckW * 0.65, neckTop - neckW * 0.40, neckW * 1.30, neckW * 0.60);

        // Spherical pot belly
        gc.setFill(clay);
        gc.fillOval(cx - r, bodyCy - r, r * 2, r * 2);
        gc.setStroke(ink);
        gc.strokeOval(cx - r, bodyCy - r, r * 2, r * 2);

        // Decorative incised gold band around belly
        gc.setStroke(gold);
        gc.setLineWidth(1.4);
        gc.strokeLine(cx - r * 0.92, bodyCy, cx + r * 0.92, bodyCy);
        fillDiamond(gc, cx, bodyCy, 4, 4);
        return canvas;
    }

    public static Canvas netelaWeaving(double width, double height, boolean muted) {
        Canvas canvas = new Canvas(width, height);
        GraphicsContext gc = canvas.getGraphicsContext2D();
        double padX = width * 0.16;
        double padY = height * 0.16;
        double w = width - padX * 2;
        double h = height - padY * 2;

        Color cloth = muted ? C_CREAM.deriveColor(0, 1.0, 1.0, 0.55) : C_PAGE;
        Color ink = muted ? C_MUTED.deriveColor(0, 0.5, 1.0, 0.35) : C_SIDEBAR;
        Color red = muted ? C_RED.deriveColor(0, 0.3, 1.0, 0.25) : C_RED;
        Color gold = muted ? C_GOLD.deriveColor(0, 0.3, 1.0, 0.35) : C_GOLD;
        Color green = muted ? C_GREEN.deriveColor(0, 0.3, 1.0, 0.25) : C_GREEN;

        gc.setFill(cloth);
        gc.fillRect(padX, padY, w, h);
        gc.setStroke(ink);
        gc.setLineWidth(1.4);
        gc.strokeRect(padX, padY, w, h);

        // Vertical warp pinstripe lines
        gc.setStroke(C_CREAM);
        for (double x = padX + 10; x < padX + w - 8; x += 10) {
            gc.strokeLine(x, padY + 1, x, padY + h * 0.68);
        }

        // Woven tibeb border band near hem
        double bandY = padY + h * 0.66;
        double bandH = h * 0.22;
        gc.setFill(ink);
        gc.fillRect(padX, bandY, w, bandH);
        double step = Math.max(14, bandH);
        for (double x = padX + step * 0.5; x < padX + w - 2; x += step) {
            gc.setFill(gold);
            fillDiamond(gc, x, bandY + bandH * 0.5, step * 0.34, bandH * 0.36);
            gc.setFill(red);
            fillDiamond(gc, x, bandY + bandH * 0.5, step * 0.16, bandH * 0.16);
        }
        gc.setFill(green);
        gc.fillRect(padX, bandY - 4, w, 3);
        return canvas;
    }

    public static Canvas woodworkCarving(double width, double height, boolean muted) {
        Canvas canvas = new Canvas(width, height);
        GraphicsContext gc = canvas.getGraphicsContext2D();
        double cx = width * 0.5;
        double topY = height * 0.22;
        double stemTop = height * 0.40;
        double stemBot = height * 0.76;
        double footY = height * 0.86;
        double w = width * 0.56;

        Color timber = muted ? C_MUTED.deriveColor(0, 0.5, 1.0, 0.35) : C_SIDEBAR;
        Color accent = muted ? C_GOLD.deriveColor(0, 0.3, 1.0, 0.35) : C_GOLD;
        Color ink = muted ? C_MUTED.deriveColor(0, 0.5, 1.0, 0.45) : C_HEADER;

        // Curved Ethiopian headrest silhouette
        gc.setFill(timber);
        gc.fillPolygon(
                new double[]{cx - w * 0.48, cx, cx + w * 0.48, cx + w * 0.34, cx, cx - w * 0.34},
                new double[]{topY, topY + 10, topY, stemTop, stemTop + 6, stemTop}, 6);
        gc.fillRect(cx - w * 0.14, stemTop, w * 0.28, stemBot - stemTop);
        gc.fillRoundRect(cx - w * 0.40, stemBot, w * 0.80, footY - stemBot, 4, 4);

        gc.setStroke(ink);
        gc.setLineWidth(1.4);
        gc.strokeRoundRect(cx - w * 0.40, stemBot, w * 0.80, footY - stemBot, 4, 4);

        // Carved geometric inlay diamonds
        double midY = (stemTop + stemBot) * 0.5;
        gc.setStroke(accent);
        gc.setLineWidth(1.4);
        strokeDiamond(gc, cx, midY, w * 0.11);
        gc.setFill(accent);
        fillDiamond(gc, cx, (topY + stemTop) * 0.5 + 3, 4, 4);
        return canvas;
    }

    public static Canvas forCraft(String categoryOrHint, double width, double height, boolean muted) {
        String s = categoryOrHint == null ? "" : categoryOrHint.toLowerCase(Locale.ROOT);
        if (s.contains("pot") || s.contains("clay") || s.contains("ceramic") || s.contains("jebena")) {
            return jebenaPot(width, height, muted);
        }
        if (s.contains("weav") || s.contains("textile") || s.contains("loom") || s.contains("cotton") || s.contains("shema")) {
            return netelaWeaving(width, height, muted);
        }
        if (s.contains("wood") || s.contains("carv") || s.contains("timber")) {
            return woodworkCarving(width, height, muted);
        }
        return mesobBasket(width, height, muted);
    }

    public static Canvas heroCraftTableau(double width, double height) {
        Canvas canvas = new Canvas(width, height);
        paintHeroCraftTableau(canvas, width, height);
        return canvas;
    }

    public static void paintHeroCraftTableau(Canvas canvas, double width, double height) {
        if (width <= 20 || height <= 20) {
            return;
        }
        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.clearRect(0, 0, width, height);

        double cx = width * 0.50;
        double cy = height * 0.52;
        double baseR = Math.min(width, height) * 0.36;

        // Geometric Ethiopian diamond lattice aura behind vessels
        gc.setStroke(C_SIDEBAR);
        gc.setLineWidth(1.5);
        for (int ring = 1; ring <= 4; ring++) {
            double r = baseR * (0.65 + ring * 0.16);
            gc.strokeOval(cx - r, cy - r, r * 2, r * 2);
        }
        gc.setStroke(C_GOLD.deriveColor(0, 1.0, 1.0, 0.32));
        gc.setLineWidth(1.2);
        strokeDiamond(gc, cx, cy, baseR * 1.16);
        strokeDiamond(gc, cx, cy, baseR * 0.94);

        // Large concentric woven mesob basket disc/lid centered slightly upper-right
        double basketCx = width * 0.56;
        double basketCy = height * 0.45;
        double basketR = Math.min(width, height) * 0.25;

        gc.setFill(C_CREAM);
        gc.fillOval(basketCx - basketR, basketCy - basketR, basketR * 2, basketR * 2);
        gc.setStroke(C_GOLD);
        gc.setLineWidth(2.4);
        gc.strokeOval(basketCx - basketR, basketCy - basketR, basketR * 2, basketR * 2);

        Color[] ringColors = {C_RED, C_GOLD, C_GREEN, C_SIDEBAR, C_RED, C_GOLD};
        for (int i = 1; i <= 5; i++) {
            double r = basketR * (1.0 - i * 0.15);
            gc.setStroke(ringColors[i - 1]);
            gc.setLineWidth(3.0);
            gc.strokeOval(basketCx - r, basketCy - r, r * 2, r * 2);
        }
        // Woven radial basket stars
        gc.setStroke(C_SIDEBAR);
        gc.setLineWidth(1.4);
        for (int a = 0; a < 12; a++) {
            double rad = Math.toRadians(a * 30.0);
            gc.strokeLine(
                    basketCx + Math.cos(rad) * basketR * 0.22,
                    basketCy + Math.sin(rad) * basketR * 0.22,
                    basketCx + Math.cos(rad) * basketR * 0.94,
                    basketCy + Math.sin(rad) * basketR * 0.94);
        }
        gc.setFill(C_RED);
        fillDiamond(gc, basketCx, basketCy, basketR * 0.22);
        gc.setFill(C_GOLD);
        fillDiamond(gc, basketCx, basketCy, basketR * 0.11);

        // Foreground Ethiopian clay jebena on woven straw ring (lower-left balancing the mesob)
        double potCx = width * 0.36;
        double potCy = height * 0.68;
        double potR = Math.min(width, height) * 0.135;

        // Straw woven base stand
        gc.setFill(C_GOLD);
        gc.fillRoundRect(potCx - potR * 0.72, potCy + potR * 0.72, potR * 1.44, potR * 0.34, 6, 6);
        gc.setStroke(C_HEADER);
        gc.setLineWidth(1.5);
        gc.strokeRoundRect(potCx - potR * 0.72, potCy + potR * 0.72, potR * 1.44, potR * 0.34, 6, 6);

        // Jebena spout & arched handle
        Color clay = Color.web("#92301C");
        gc.setStroke(clay);
        gc.setLineCap(StrokeLineCap.ROUND);
        gc.setLineWidth(Math.max(4.5, potR * 0.22));
        gc.strokeLine(potCx - potR * 0.68, potCy - potR * 0.22, potCx - potR * 1.30, potCy - potR * 1.05);
        gc.strokeArc(potCx + potR * 0.26, potCy - potR * 1.24, potR * 0.96, potR * 1.26,
                -80, 175, javafx.scene.shape.ArcType.OPEN);

        // Neck + clay cap
        double nw = potR * 0.38;
        double nTop = potCy - potR * 1.80;
        gc.setFill(clay);
        gc.fillRect(potCx - nw * 0.5, nTop, nw, potR * 0.98);
        gc.setStroke(C_CREAM);
        gc.setLineWidth(1.2);
        gc.strokeRect(potCx - nw * 0.5, nTop, nw, potR * 0.98);
        gc.setFill(C_GOLD);
        gc.fillOval(potCx - nw * 0.68, nTop - nw * 0.42, nw * 1.36, nw * 0.62);

        // Spherical belly + incised gold belt
        gc.setFill(clay);
        gc.fillOval(potCx - potR, potCy - potR, potR * 2, potR * 2);
        gc.setStroke(C_GOLD);
        gc.setLineWidth(1.6);
        gc.strokeOval(potCx - potR, potCy - potR, potR * 2, potR * 2);
        gc.strokeLine(potCx - potR * 0.94, potCy, potCx + potR * 0.94, potCy);
        gc.setFill(C_CREAM);
        fillDiamond(gc, potCx, potCy, 4.5, 4.5);

        // Corner diamond thread ticks
        double[] tx = {width * 0.14, width * 0.86, width * 0.16, width * 0.84};
        double[] ty = {height * 0.18, height * 0.16, height * 0.84, height * 0.82};
        for (int i = 0; i < tx.length; i++) {
            gc.setFill(i % 2 == 0 ? C_GOLD : C_GREEN);
            fillDiamond(gc, tx[i], ty[i], 5, 5);
        }
    }

    public static void paintHeroWovenBackdrop(Canvas canvas, double width, double height) {
        if (width <= 0 || height <= 0) {
            return;
        }
        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.setFill(C_HEADER);
        gc.fillRect(0, 0, width, height);

        // Subtle vertical woven warp stripes matching the dark coffee striped hero in Home.png
        gc.setStroke(Color.web("#2B1A12"));
        gc.setLineWidth(1.0);
        for (double x = 18; x < width; x += 22) {
            gc.strokeLine(x, 0, x, height);
        }
        // Subtle horizontal weft accent rules near top and bottom edges
        gc.setStroke(C_SIDEBAR);
        gc.setLineWidth(1.0);
        gc.strokeLine(0, 14, width, 14);
        gc.strokeLine(0, height - 14, width, height - 14);
    }

    private static void fillDiamond(GraphicsContext gc, double cx, double cy, double r) {
        fillDiamond(gc, cx, cy, r, r);
    }

    private static void fillDiamond(GraphicsContext gc, double cx, double cy, double rx, double ry) {
        gc.fillPolygon(
                new double[]{cx, cx + rx, cx, cx - rx},
                new double[]{cy - ry, cy, cy + ry, cy},
                4);
    }

    private static void strokeDiamond(GraphicsContext gc, double cx, double cy, double r) {
        gc.strokePolygon(
                new double[]{cx, cx + r, cx, cx - r},
                new double[]{cy - r, cy, cy + r, cy},
                4);
    }
}
