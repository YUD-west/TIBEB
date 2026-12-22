package com.tibeb.ui;

import javax.swing.JComponent;
import java.awt.BasicStroke;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;

/**
 * Pure Java 2D Ethiopian woven diamond (tibeb) trim banner for visual framing.
 */
public class TibebPatternBanner extends JComponent {

    private final int heightPx;

    public TibebPatternBanner() {
        this(10);
    }

    public TibebPatternBanner(int heightPx) {
        this.heightPx = Math.max(6, heightPx);
        setPreferredSize(new Dimension(200, this.heightPx));
        setMinimumSize(new Dimension(40, this.heightPx));
        setOpaque(true);
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();

            g2.setColor(TibebTheme.FOREST_GREEN);
            g2.fillRect(0, 0, w, h);

            // Top and bottom gold woven threads
            g2.setColor(TibebTheme.HERITAGE_GOLD);
            g2.fillRect(0, 0, w, 1);
            g2.fillRect(0, h - 1, w, 1);

            int step = Math.max(12, h + 4);
            double cy = h / 2.0;
            double rx = step * 0.38;
            double ry = Math.max(2.0, h * 0.34);

            g2.setStroke(new BasicStroke(1.2f));
            for (int x = step / 2; x < w + step; x += step) {
                Path2D.Double diamond = new Path2D.Double();
                diamond.moveTo(x, cy - ry);
                diamond.lineTo(x + rx, cy);
                diamond.lineTo(x, cy + ry);
                diamond.lineTo(x - rx, cy);
                diamond.closePath();

                g2.setColor(TibebTheme.HERITAGE_GOLD);
                g2.fill(diamond);

                g2.setColor(TibebTheme.IVORY);
                double dotR = Math.max(1.2, ry * 0.35);
                g2.fillOval((int) Math.round(x - dotR), (int) Math.round(cy - dotR),
                        (int) Math.max(2, Math.round(dotR * 2)), (int) Math.max(2, Math.round(dotR * 2)));
            }
        } finally {
            g2.dispose();
        }
    }
}
