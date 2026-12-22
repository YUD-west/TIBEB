package com.tibeb.ui;

import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.List;

/**
 * Smooth Java 2D animated horizontal summary chart for existing ReportService metrics.
 * Visualizes provided metrics only without inventing additional calculations.
 */
public class AnimatedSummaryBarChart extends JPanel {

    public record BarMetric(String label, long value, String displayValue, Color color) {
    }

    private List<BarMetric> metrics = List.of();
    private double progress = 1.0;
    private Timer animationTimer;

    public AnimatedSummaryBarChart() {
        setBackground(TibebTheme.CARD_WHITE);
        setBorder(BorderFactory.createLineBorder(TibebTheme.BORDER_SAND, 1));
        setPreferredSize(new Dimension(360, 170));
    }

    public List<BarMetric> getMetrics() {
        return metrics;
    }

    public void setMetrics(List<BarMetric> nextMetrics) {
        this.metrics = nextMetrics == null ? List.of() : List.copyOf(nextMetrics);
        stopAnimation();
        if (this.metrics.isEmpty()) {
            this.progress = 1.0;
            repaint();
            return;
        }
        this.progress = 0.05;
        long startNanos = System.nanoTime();
        long durationNanos = 280_000_000L;
        animationTimer = new Timer(16, e -> {
            double t = Math.min(1.0, (System.nanoTime() - startNanos) / (double) durationNanos);
            this.progress = 1.0 - Math.pow(1.0 - t, 3.0);
            repaint();
            if (t >= 1.0) {
                stopAnimation();
            }
        });
        animationTimer.start();
    }

    public void stopAnimation() {
        if (animationTimer != null) {
            animationTimer.stop();
            animationTimer = null;
        }
    }

    @Override
    public void removeNotify() {
        stopAnimation();
        super.removeNotify();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            int w = getWidth();
            int h = getHeight();
            if (metrics.isEmpty()) {
                g2.setFont(TibebTheme.FONT_SMALL);
                g2.setColor(TibebTheme.MUTED_SLATE);
                g2.drawString("Generate a report to view metric visualization.", 16, h / 2);
                return;
            }

            long maxVal = 1L;
            for (BarMetric m : metrics) {
                if (m.value() > maxVal) {
                    maxVal = m.value();
                }
            }

            int padX = 16;
            int padY = 14;
            int count = metrics.size();
            int rowHeight = Math.max(24, (h - padY * 2) / Math.max(1, count));
            int labelCol = Math.min(175, Math.max(110, w / 3));
            int valueCol = 115;
            int trackWidth = Math.max(60, w - padX * 2 - labelCol - valueCol - 16);

            g2.setFont(TibebTheme.FONT_SMALL);
            FontMetrics fm = g2.getFontMetrics();

            for (int i = 0; i < count; i++) {
                BarMetric m = metrics.get(i);
                int y = padY + i * rowHeight;
                int textY = y + Math.max(14, (rowHeight + fm.getAscent() - fm.getDescent()) / 2);

                g2.setColor(TibebTheme.CHARCOAL_INK);
                g2.setFont(TibebTheme.FONT_BOLD);
                g2.drawString(trimToWidth(m.label(), fm, labelCol - 8), padX, textY);

                int barX = padX + labelCol;
                int barH = Math.min(16, Math.max(10, rowHeight - 12));
                int barY = y + (rowHeight - barH) / 2;

                g2.setColor(TibebTheme.WARM_PARCHMENT);
                g2.fillRoundRect(barX, barY, trackWidth, barH, 8, 8);

                double ratio = m.value() <= 0 ? 0.0 : (m.value() / (double) maxVal);
                int fillW = (int) Math.round(trackWidth * ratio * progress);
                if (m.value() > 0 && fillW < 6) {
                    fillW = 6;
                }
                g2.setColor(m.color() != null ? m.color() : TibebTheme.DEEP_MOSS);
                g2.fillRoundRect(barX, barY, fillW, barH, 8, 8);

                g2.setColor(TibebTheme.FOREST_GREEN);
                g2.setFont(TibebTheme.FONT_SMALL);
                g2.drawString(m.displayValue(), barX + trackWidth + 10, textY);
            }
        } finally {
            g2.dispose();
        }
    }

    private static String trimToWidth(String text, FontMetrics fm, int maxWidth) {
        if (text == null) {
            return "";
        }
        if (fm.stringWidth(text) <= maxWidth) {
            return text;
        }
        String suffix = "...";
        int end = text.length();
        while (end > 1 && fm.stringWidth(text.substring(0, end) + suffix) > maxWidth) {
            end--;
        }
        return text.substring(0, end) + suffix;
    }
}
