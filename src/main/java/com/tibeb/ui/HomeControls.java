package com.tibeb.ui;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.Timer;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

/**
 * Custom Java 2D landing chrome controls: smooth hover tracker, brand lockup, nav tabs, pills, status pill, route hint.
 */
final class HomeControls {

    private HomeControls() {
    }

    static final class HoverEffect {
        private float v;
        private boolean target;
        private final Timer timer;

        HoverEffect(JComponent c) {
            timer = new Timer(15, e -> {
                float goal = target ? 1f : 0f;
                v += (goal - v) * 0.28f;
                if (Math.abs(goal - v) < 0.01f) {
                    v = goal;
                    ((Timer) e.getSource()).stop();
                }
                c.repaint();
            });
            c.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    target = true;
                    timer.start();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    target = false;
                    timer.start();
                }
            });
        }

        float get() {
            return v;
        }

        void stop() {
            timer.stop();
        }
    }

    static final class BrandButton extends JButton {
        private boolean showTag = true;

        BrandButton() {
            super("TIBEB");
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            getAccessibleContext().setAccessibleName("TIBEB home");
        }

        void setShowTag(boolean s) {
            this.showTag = s;
        }

        private static Font wordFont() {
            return HomeFonts.tracked(HomeFonts.semibold(21f), 0.34f);
        }

        private static Font tagFont() {
            return HomeFonts.tracked(HomeFonts.medium(10.5f), 0.14f);
        }

        @Override
        public Dimension getPreferredSize() {
            float word = HomeFonts.width(wordFont(), "TIBEB") + 10 + HomeFonts.width(HomeFonts.geez(18f), "ጥበብ");
            float tag = showTag ? HomeFonts.width(tagFont(), "ARTISAN DIGITAL IDENTITY") : 0;
            return new Dimension(Math.round(54 + Math.max(word, tag)) + 4, 72);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            HomeFonts.aa(g);
            int h = getHeight();
            HomeArt.paintMark(g, 0, (h - 40) / 2.0, 40);
            float x = 54;
            Font wf = wordFont();
            g.setFont(wf);
            FontMetrics fm = g.getFontMetrics();
            float baseline = showTag ? h / 2f - 2 : h / 2f + fm.getAscent() / 2f - 2;
            g.setColor(TibebTheme.IVORY);
            g.drawString("TIBEB", x, baseline);
            g.setFont(HomeFonts.geez(18f));
            g.setColor(HomeArt.GOLD_HI);
            g.drawString("ጥበብ", x + HomeFonts.width(wf, "TIBEB") + 10, baseline);
            if (showTag) {
                g.setFont(tagFont());
                g.setColor(HomeArt.withAlpha(TibebTheme.IVORY, 0.6));
                g.drawString("ARTISAN DIGITAL IDENTITY", x, baseline + 17);
            }
            g.dispose();
        }
    }

    static final class NavTab extends JButton {
        private final HoverEffect hover;
        private final boolean active;
        private final boolean dropdown;
        private boolean mouseFocus;

        NavTab(String text, boolean active, boolean dropdown) {
            super(text);
            this.active = active;
            this.dropdown = dropdown;
            this.hover = new HoverEffect(this);
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    mouseFocus = true;
                }
            });
            addFocusListener(new FocusAdapter() {
                @Override
                public void focusLost(FocusEvent e) {
                    mouseFocus = false;
                    repaint();
                }

                @Override
                public void focusGained(FocusEvent e) {
                    repaint();
                }
            });
        }

        void stopAnimation() {
            hover.stop();
        }

        private Font font() {
            return HomeFonts.tracked(HomeFonts.medium(13.5f), 0.03f);
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(Math.round(HomeFonts.width(font(), getText())) + 36 + (dropdown ? 17 : 0), 72);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            HomeFonts.aa(g);
            float hv = hover.get();
            Color c = active ? TibebTheme.SOFT_GOLD : HomeArt.mix(HomeArt.withAlpha(TibebTheme.IVORY, 0.78), Color.WHITE, hv);
            g.setColor(c);
            g.setFont(font());
            FontMetrics fm = g.getFontMetrics();
            float ty = (getHeight() - fm.getHeight()) / 2f + fm.getAscent();
            g.drawString(getText(), 18f, ty);
            if (dropdown) {
                float cx = 18f + HomeFonts.width(font(), getText()) + 7;
                g.setStroke(new BasicStroke(1.5f));
                g.drawPolyline(
                        new int[]{Math.round(cx), Math.round(cx + 3.5f), Math.round(cx + 7)},
                        new int[]{Math.round(getHeight() / 2f - 1.5f), Math.round(getHeight() / 2f + 2f), Math.round(getHeight() / 2f - 1.5f)},
                        3);
            }
            double scale = active ? 1.0 : 0.5 * hv;
            if (scale > 0.01) {
                double bw = (getWidth() - 36) * scale;
                double bx = 18 + ((getWidth() - 36) - bw) / 2;
                g.setColor(TibebTheme.HERITAGE_GOLD);
                g.fill(new RoundRectangle2D.Double(bx, getHeight() - 2, bw, 3, 3, 3));
            }
            if (hasFocus() && !mouseFocus) {
                g.setColor(HomeArt.GOLD_HI);
                g.setStroke(new BasicStroke(2f));
                g.drawRoundRect(6, 14, getWidth() - 12, getHeight() - 28, 8, 8);
            }
            g.dispose();
        }
    }

    static final class PillButton extends JButton {
        enum Kind { CTA_PRIMARY, CTA_GLASS, HDR_GOLD, HDR_GHOST, FOOTER_GHOST }

        private Kind kind;
        private final boolean arrow;
        private final HoverEffect hover;
        private boolean mouseFocus;
        private float alpha = 1f;

        PillButton(String text, Kind kind, boolean arrow) {
            super(text);
            this.kind = kind;
            this.arrow = arrow;
            this.hover = new HoverEffect(this);
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setRolloverEnabled(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            getAccessibleContext().setAccessibleName(text);
            addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    mouseFocus = true;
                }
            });
            addFocusListener(new FocusAdapter() {
                @Override
                public void focusLost(FocusEvent e) {
                    mouseFocus = false;
                    repaint();
                }

                @Override
                public void focusGained(FocusEvent e) {
                    repaint();
                }
            });
        }

        void stopAnimation() {
            hover.stop();
        }

        void setKind(Kind kind) {
            this.kind = kind;
            repaint();
        }

        void setAlpha(float alpha) {
            this.alpha = alpha;
            repaint();
        }

        private boolean cta() {
            return kind == Kind.CTA_PRIMARY || kind == Kind.CTA_GLASS;
        }

        private boolean footer() {
            return kind == Kind.FOOTER_GHOST;
        }

        int margin() {
            return cta() ? 14 : (footer() ? 2 : 3);
        }

        private Font font() {
            float sz = cta() ? 14.5f : (footer() ? 11.5f : 13f);
            return HomeFonts.tracked(HomeFonts.semibold(sz), 0.03f);
        }

        @Override
        public Dimension getPreferredSize() {
            int pad = cta() ? 28 : (footer() ? 12 : 20);
            float tw = HomeFonts.width(font(), getText());
            int w = Math.round(pad * 2 + tw + (arrow ? 30 : 0));
            int h = cta() ? 54 : (footer() ? 26 : 38);
            return new Dimension(w + 2 * margin(), h + 2 * margin());
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            HomeFonts.aa(g);
            g.setComposite(AlphaComposite.SrcOver.derive(Math.max(0f, Math.min(1f, alpha))));
            float hv = hover.get();
            int m = margin();
            int w = getWidth() - 2 * m;
            int h = getHeight() - 2 * m;
            double lift = cta() ? -2 * hv : 0;
            double arc = cta() ? 12 : h;
            double x = m;
            double y = m + lift;
            RoundRectangle2D face = new RoundRectangle2D.Double(x, y, w, h, arc, arc);
            Color text;

            switch (kind) {
                case CTA_PRIMARY -> {
                    for (int i = 6; i >= 1; i--) {
                        g.setColor(HomeArt.withAlpha(TibebTheme.HERITAGE_GOLD, (0.05 + 0.04 * hv) * (7 - i) / 6.0));
                        g.fill(new RoundRectangle2D.Double(x - i, y - i + 8, w + 2 * i, h + 2 * i, arc + i, arc + i));
                    }
                    g.setPaint(new GradientPaint(0, (float) y, HomeArt.GOLD_HI, 0, (float) (y + h), TibebTheme.HERITAGE_GOLD));
                    g.fill(face);
                    g.setColor(new Color(255, 255, 255, 90));
                    g.setClip(face);
                    g.drawLine((int) x + 8, (int) y + 1, (int) (x + w - 8), (int) y + 1);
                    g.setClip(null);
                    text = HomeArt.INK_DARK;
                }
                case CTA_GLASS -> {
                    g.setColor(new Color(10, 28, 19, 96));
                    g.fill(face);
                    g.setColor(HomeArt.withAlpha(TibebTheme.IVORY, 0.08 + 0.10 * hv));
                    g.fill(face);
                    g.setColor(HomeArt.mix(HomeArt.withAlpha(TibebTheme.IVORY, 0.5), Color.WHITE, hv));
                    g.setStroke(new BasicStroke(1f));
                    g.draw(new RoundRectangle2D.Double(x + .5, y + .5, w - 1, h - 1, arc, arc));
                    text = TibebTheme.IVORY;
                }
                case HDR_GOLD -> {
                    g.setColor(HomeArt.mix(TibebTheme.HERITAGE_GOLD, HomeArt.GOLD_HI, hv));
                    g.fill(face);
                    text = new Color(0x1A, 0x1D, 0x18);
                }
                case FOOTER_GHOST -> {
                    g.setColor(HomeArt.rgba(20, 53, 40, 0.72 + 0.18 * hv));
                    g.fill(face);
                    g.setColor(HomeArt.withAlpha(TibebTheme.HERITAGE_GOLD, 0.55 + 0.35 * hv));
                    g.setStroke(new BasicStroke(1f));
                    g.draw(new RoundRectangle2D.Double(x + .5, y + .5, w - 1, h - 1, arc, arc));
                    text = TibebTheme.SOFT_GOLD;
                }
                default -> {
                    g.setColor(HomeArt.withAlpha(TibebTheme.IVORY, 0.10 * hv));
                    g.fill(face);
                    g.setColor(HomeArt.withAlpha(TibebTheme.IVORY, 0.45));
                    g.setStroke(new BasicStroke(1f));
                    g.draw(new RoundRectangle2D.Double(x + .5, y + .5, w - 1, h - 1, arc, arc));
                    text = TibebTheme.IVORY;
                }
            }

            Font f = font();
            g.setFont(f);
            g.setColor(text);
            FontMetrics fm = g.getFontMetrics();
            float tw = HomeFonts.width(f, getText());
            float contentW = tw + (arrow ? 30 : 0);
            float tx = (float) (x + (w - contentW) / 2f);
            float ty = (float) (y + (h - fm.getHeight()) / 2f + fm.getAscent());
            g.drawString(getText(), tx, ty);

            if (arrow) {
                g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                double ax = tx + tw + 12 + 4 * hv;
                double ay = y + h / 2.0 - 6;
                Path2D p = new Path2D.Double();
                p.moveTo(ax + 1, ay + 6);
                p.lineTo(ax + 16, ay + 6);
                p.moveTo(ax + 11, ay + 1);
                p.lineTo(ax + 16, ay + 6);
                p.lineTo(ax + 11, ay + 11);
                g.draw(p);
            }

            if (hasFocus() && !mouseFocus) {
                g.setColor(HomeArt.GOLD_HI);
                g.setStroke(new BasicStroke(2f));
                g.draw(new RoundRectangle2D.Double(x - 3, y - 3, w + 6, h + 6, arc + 4, arc + 4));
            }
            g.dispose();
        }
    }

    static final class StatusPill extends JComponent {
        private String text;

        StatusPill(String text) {
            this.text = text;
        }

        void setText(String t) {
            this.text = t;
            revalidate();
            repaint();
        }

        String getText() {
            return text;
        }

        private Font font() {
            return HomeFonts.tracked(HomeFonts.regular(12f), 0.03f);
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(Math.round(HomeFonts.width(font(), text)) + 42, 30);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            HomeFonts.aa(g);
            int w = getWidth();
            int h = getHeight();
            g.setColor(HomeArt.withAlpha(TibebTheme.HERITAGE_GOLD, 0.10));
            g.fillRoundRect(0, 0, w - 1, h - 1, h, h);
            g.setColor(HomeArt.withAlpha(TibebTheme.HERITAGE_GOLD, 0.55));
            g.drawRoundRect(0, 0, w - 1, h - 1, h, h);
            g.setColor(TibebTheme.HERITAGE_GOLD);
            g.fillOval(14, h / 2 - 3, 6, 6);
            g.setFont(font());
            g.setColor(TibebTheme.SOFT_GOLD);
            FontMetrics fm = g.getFontMetrics();
            g.drawString(text, 28f, (h - fm.getHeight()) / 2f + fm.getAscent());
            g.dispose();
        }
    }

    static final class RouteHint extends JComponent {
        private String dest = "";
        private String kind = "";

        RouteHint() {
            setVisible(false);
            setFocusable(false);
        }

        void set(String dest, String kind) {
            this.dest = dest == null ? "" : dest;
            this.kind = kind == null ? "" : kind;
            setVisible(!this.dest.isEmpty());
            revalidate();
            repaint();
        }

        boolean hasRoute() {
            return !dest.isEmpty();
        }

        private String head() {
            return "Enter opens " + dest + " · detected ";
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(
                    Math.round(HomeFonts.width(HomeFonts.regular(12f), head())
                            + HomeFonts.width(HomeFonts.semibold(12f), kind)) + 24,
                    30);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            HomeFonts.aa(g);
            int w = getWidth();
            int h = getHeight();
            g.setColor(HomeArt.rgba(12, 32, 22, 0.94));
            g.fillRoundRect(0, 0, w - 1, h - 1, 8, 8);
            g.setColor(HomeArt.withAlpha(TibebTheme.HERITAGE_GOLD, 0.4));
            g.drawRoundRect(0, 0, w - 1, h - 1, 8, 8);
            g.setColor(TibebTheme.SOFT_GOLD);
            g.setFont(HomeFonts.regular(12f));
            FontMetrics fm = g.getFontMetrics();
            float y = (h - fm.getHeight()) / 2f + fm.getAscent();
            g.drawString(head(), 12f, y);
            g.setFont(HomeFonts.semibold(12f));
            g.drawString(kind, 12f + HomeFonts.width(HomeFonts.regular(12f), head()), y);
            g.dispose();
        }
    }
}
