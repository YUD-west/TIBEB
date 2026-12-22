package com.tibeb.ui;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JTextField;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BasicStroke;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.util.function.Consumer;

/**
 * Collapsible header search pill that smoothly expands to route keywords, passport codes, or SKUs.
 */
final class HomeSearchBox extends JComponent {

    static final int H = 38;

    final JTextField field = new JTextField();
    private final Timer anim;
    private float t;
    private boolean open;
    private int expandedWidth = 300;
    private Consumer<String> onChange = s -> {};
    private Consumer<String> onSubmit = s -> {};

    HomeSearchBox() {
        setFocusable(false);
        field.setOpaque(false);
        field.setBorder(BorderFactory.createEmptyBorder());
        field.setForeground(TibebTheme.IVORY);
        field.setCaretColor(HomeArt.GOLD_HI);
        field.setSelectionColor(HomeArt.withAlpha(TibebTheme.HERITAGE_GOLD, 0.45));
        field.setSelectedTextColor(TibebTheme.IVORY);
        field.setFont(HomeFonts.regular(13f));
        field.putClientProperty("JTextField.placeholderText", "Keyword, passport code or SKU");
        field.putClientProperty("JComponent.outline", null);
        field.getAccessibleContext().setAccessibleName("Search by keyword, passport code or SKU");
        field.setVisible(false);
        add(field);

        field.getDocument().addDocumentListener(new DocumentListener() {
            void fire() {
                if (!open && !field.getText().isEmpty()) {
                    open = true;
                    t = 1f;
                    field.setVisible(true);
                }
                onChange.accept(field.getText());
            }

            @Override
            public void insertUpdate(DocumentEvent e) {
                fire();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                fire();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                fire();
            }
        });
        field.addActionListener(e -> {
            String q = field.getText().trim();
            if (!q.isEmpty()) {
                onSubmit.accept(q);
            }
        });
        field.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ESCAPE) {
                    field.setText("");
                    collapse();
                }
            }
        });
        field.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                if (field.getText().isEmpty()) {
                    collapse();
                }
            }
        });
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (e.getX() < H) {
                    if (open && field.getText().isEmpty()) {
                        collapse();
                    } else {
                        expand();
                    }
                }
            }
        });
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        anim = new Timer(15, e -> {
            float goal = open ? 1f : 0f;
            t += (goal - t) * 0.22f;
            if (Math.abs(goal - t) < 0.01f) {
                t = goal;
                ((Timer) e.getSource()).stop();
            }
            field.setVisible(t > 0.55f);
            if (getParent() != null) {
                getParent().doLayout();
                getParent().repaint();
            }
        });
    }

    boolean isOpen() {
        return open;
    }

    void stopAnimation() {
        anim.stop();
    }

    void onChange(Consumer<String> c) {
        this.onChange = c;
    }

    void onSubmit(Consumer<String> c) {
        this.onSubmit = c;
    }

    void setExpandedWidth(int w) {
        this.expandedWidth = w;
    }

    int currentWidth() {
        return Math.round(H + (expandedWidth - H) * t);
    }

    void expand() {
        open = true;
        anim.start();
        field.setVisible(true);
        if (getParent() != null) {
            getParent().doLayout();
            getParent().repaint();
        }
        field.requestFocusInWindow();
    }

    void collapse() {
        open = false;
        anim.start();
        if (field.hasFocus() && getParent() != null) {
            getParent().requestFocusInWindow();
        }
    }

    void reset() {
        open = false;
        t = 0f;
        anim.stop();
        field.setVisible(false);
        if (!field.getText().isEmpty()) {
            field.setText("");
        }
        if (field.hasFocus() && getParent() != null) {
            getParent().requestFocusInWindow();
        }
        if (getParent() != null) {
            getParent().doLayout();
            getParent().repaint();
        }
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(currentWidth(), H);
    }

    @Override
    public void setBounds(int x, int y, int w, int h) {
        super.setBounds(x, y, w, h);
        doLayout();
    }

    @Override
    public void doLayout() {
        field.setBounds(36, 0, Math.max(0, getWidth() - 50), H);
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        HomeFonts.aa(g);
        int w = getWidth();
        boolean focused = field.hasFocus();
        g.setColor(HomeArt.withAlpha(TibebTheme.IVORY, focused ? 0.10 : 0.06));
        g.fillRoundRect(0, 0, w - 1, H - 1, H, H);
        g.setColor(focused ? HomeArt.withAlpha(TibebTheme.HERITAGE_GOLD, 0.8) : HomeArt.withAlpha(TibebTheme.IVORY, 0.22));
        g.setStroke(new BasicStroke(focused ? 1.4f : 1f));
        g.drawRoundRect(0, 0, w - 1, H - 1, H, H);
        g.setColor(HomeArt.withAlpha(TibebTheme.IVORY, 0.88));
        g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Ellipse2D.Double(11, 11, 9.2, 9.2));
        g.draw(new Line2D.Double(18.6, 18.6, 25, 25));
        g.dispose();
    }
}
