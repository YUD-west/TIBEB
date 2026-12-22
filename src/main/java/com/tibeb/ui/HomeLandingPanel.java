package com.tibeb.ui;

import com.tibeb.service.AdminSummary;

import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.KeyStroke;
import javax.swing.Timer;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Component;
import java.awt.Composite;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * TIBEB Home / Landing screen featuring full-bleed muted offline MP4 background playback
 * via JavaFX MediaPlayer/JFXPanel, automatic fallback to the Java 2D motion diagram,
 * cinematic dark-emerald readability overlays, smart search routing, and live Auth sync.
 */
final class HomeLandingPanel extends JPanel {

    private static final int FOOTER_H = 38;
    private static final Pattern PASSPORT = Pattern.compile("^TIBEB-\\d{4}-\\d{6}$", Pattern.CASE_INSENSITIVE);
    private static final Pattern SKU = Pattern.compile("^SKU-\\d{4}-\\d{4}$", Pattern.CASE_INSENSITIVE);
    private static final String APP_VERSION = "v1.0";

    private final HomeBackdrop backdrop = new HomeBackdrop();
    private final HomeVideoBackground videoBg;
    private final HeroOverlay heroOverlay = new HeroOverlay();

    final HomeControls.BrandButton brand = new HomeControls.BrandButton();
    final HomeControls.NavTab tabHome = new HomeControls.NavTab("Home", true, false);
    final HomeControls.NavTab tabCatalogue = new HomeControls.NavTab("Catalogue", false, false);
    final HomeControls.NavTab tabStory = new HomeControls.NavTab("Story Access", false, false);
    final HomeControls.NavTab tabAdmin = new HomeControls.NavTab("Administration", false, true);
    final HomeSearchBox search = new HomeSearchBox();
    final HomeControls.RouteHint hint = new HomeControls.RouteHint();
    final HomeControls.StatusPill pill = new HomeControls.StatusPill("Visitor Mode (Read-Only)");
    final HomeControls.PillButton adminBtn = new HomeControls.PillButton("Admin Sign In", HomeControls.PillButton.Kind.HDR_GOLD, false);
    final HomeControls.PillButton ctaExplore = new HomeControls.PillButton("Explore Collection", HomeControls.PillButton.Kind.CTA_PRIMARY, true);
    final HomeControls.PillButton ctaVerify = new HomeControls.PillButton("Verify Story Access", HomeControls.PillButton.Kind.CTA_GLASS, false);
    final HomeControls.PillButton videoToggleBtn = new HomeControls.PillButton("Pause Video", HomeControls.PillButton.Kind.FOOTER_GHOST, false);

    private static final int DUST_COUNT = 24;
    private final double[] dustX = new double[DUST_COUNT];
    private final double[] dustY = new double[DUST_COUNT];
    private final double[] dustR = new double[DUST_COUNT];
    private final double[] dustSpeed = new double[DUST_COUNT];
    private final float[] dustAlpha = new float[DUST_COUNT];
    private final double[] dustPhase = new double[DUST_COUNT];

    private final Consumer<String> onOpenCard;
    private final Consumer<String> onSmartSearch;
    private final Runnable onAdminAuthAction;

    private final Timer timer;
    private long lastNanos;
    private long riseStartNanos;
    private double riseSec;
    private double dustClockSec;

    private int hdr = 64;
    private int frameW;
    private int heroX;
    private int blockTop;
    private int btnTop;
    private double h1Size;
    private float subSize;
    private String subLine = "Ethiopian artisan identity & craft stories.";
    private float heroRight;
    private int gapSub;
    private int gapBtn;
    private int h1LineH;
    private int subLineH;
    private boolean showFrames = true;

    private BufferedImage chrome;
    private int chromeW;
    private int chromeH;
    private double chromeScale;
    private boolean chromeVideoMode;

    HomeLandingPanel(Consumer<String> onOpenCard,
                     Consumer<String> onSmartSearch,
                     Runnable onAdminAuthAction) {
        this.onOpenCard = onOpenCard;
        this.onSmartSearch = onSmartSearch;
        this.onAdminAuthAction = onAdminAuthAction;
        this.videoBg = new HomeVideoBackground(
                this::onVideoReadyChanged,
                sec -> {});

        initDustParticles();
        setLayout(null);
        setBackground(HomeArt.DEEP_NIGHT);
        setOpaque(true);

        for (Component c : new Component[]{
                hint, brand, tabHome, tabCatalogue, tabStory, tabAdmin, search, pill, adminBtn,
                ctaExplore, ctaVerify, videoToggleBtn, heroOverlay, videoBg}) {
            add(c);
        }
        setComponentZOrder(hint, 0);
        setComponentZOrder(search, 1);
        tabAdmin.setVisible(false);
        search.setVisible(true);
        hint.setVisible(false);
        videoToggleBtn.setVisible(false);
        videoToggleBtn.addActionListener(e -> {
            videoBg.toggleUserPause();
            videoToggleBtn.setText(videoBg.isUserPaused() ? "Play Video" : "Pause Video");
            doLayout();
        });

        brand.addActionListener(e -> onOpenCard.accept(MainFrame.CARD_HOME));
        tabHome.addActionListener(e -> onOpenCard.accept(MainFrame.CARD_HOME));
        tabCatalogue.addActionListener(e -> onOpenCard.accept(MainFrame.CARD_CATALOGUE));
        tabStory.addActionListener(e -> onOpenCard.accept(MainFrame.CARD_STORY));
        ctaExplore.addActionListener(e -> onOpenCard.accept(MainFrame.CARD_CATALOGUE));
        ctaVerify.addActionListener(e -> onOpenCard.accept(MainFrame.CARD_STORY));
        adminBtn.addActionListener(e -> onAdminAuthAction.run());
        tabAdmin.addActionListener(e -> showAdminMenu());

        search.onChange(q -> {
            String[] d = route(q);
            hint.set(d == null ? null : d[0], d == null ? null : d[1]);
            doLayout();
        });
        search.onSubmit(q -> {
            String trimmed = q == null ? "" : q.trim();
            if (!trimmed.isEmpty()) {
                resetSearch();
                onSmartSearch.accept(trimmed);
            }
        });

        registerKeyboardAction((ActionEvent e) -> {
                    search.setVisible(true);
                    search.expand();
                    doLayout();
                },
                KeyStroke.getKeyStroke(KeyEvent.VK_F, InputEvent.CTRL_DOWN_MASK),
                JComponent.WHEN_IN_FOCUSED_WINDOW);

        timer = new Timer(33, e -> tick());
        addHierarchyListener(e -> {
            if (isShowing()) {
                startAnimation();
            } else {
                stopAnimation();
            }
        });
    }

    void syncAuthState(Optional<AdminSummary> currentAdmin, boolean hasAnyAdmin) {
        boolean isAdmin = currentAdmin != null && currentAdmin.isPresent();
        tabAdmin.setVisible(isAdmin);
        if (isAdmin) {
            AdminSummary a = currentAdmin.get();
            pill.setText("Administrator: " + a.fullName());
            adminBtn.setText("Return to Visitor Mode");
            adminBtn.setKind(HomeControls.PillButton.Kind.HDR_GHOST);
        } else {
            pill.setText("Visitor Mode (Read-Only)");
            adminBtn.setText(hasAnyAdmin ? "Admin Sign In" : "First-Run Admin Setup");
            adminBtn.setKind(HomeControls.PillButton.Kind.HDR_GOLD);
        }
        doLayout();
        repaint();
    }

    void resetSearch() {
        hint.set(null, null);
        search.reset();
        doLayout();
        repaint();
    }

    private void onVideoReadyChanged() {
        chrome = null;
        videoToggleBtn.setVisible(videoBg.isVideoReady());
        doLayout();
        repaint();
    }

    boolean isVideoBackgroundReady() {
        return videoBg.isVideoReady();
    }

    void startAnimation() {
        long now = System.nanoTime();
        lastNanos = now;
        if (riseSec < 2.0) {
            riseStartNanos = now - (long) (riseSec * 1_000_000_000.0);
        }
        backdrop.setRunning(true);
        videoBg.startPlayback();
        if (!timer.isRunning()) {
            timer.start();
        }
    }

    void stopAnimation() {
        backdrop.setRunning(false);
        videoBg.pausePlayback();
        timer.stop();
        search.stopAnimation();
        tabHome.stopAnimation();
        tabCatalogue.stopAnimation();
        tabStory.stopAnimation();
        tabAdmin.stopAnimation();
        adminBtn.stopAnimation();
        ctaExplore.stopAnimation();
        ctaVerify.stopAnimation();
    }

    void disposeResources() {
        stopAnimation();
        videoBg.disposePlayer();
    }

    @Override
    public void removeNotify() {
        stopAnimation();
        super.removeNotify();
    }

    private void tick() {
        long now = System.nanoTime();
        double dt = Math.min(100.0, (now - lastNanos) / 1e6);
        lastNanos = now;
        boolean videoActive = videoBg.isVideoReady();
        if (!videoActive) {
            backdrop.advance(dt);
        }
        if (riseSec < 2.0) {
            if (riseStartNanos == 0L) {
                riseStartNanos = now;
            }
            riseSec = Math.min(2.0, (now - riseStartNanos) / 1_000_000_000.0);
            positionButtons();
        }
        if (!videoActive || !videoBg.isUserPaused()) {
            advanceDust(dt / 1000.0);
        }
        if (videoActive) {
            // Repaint only static fallback/fade when rising; zero per-tick overlay repaint stalls over video
            if (riseSec < 2.0) {
                heroOverlay.repaint();
            }
            return;
        }
        repaint();
    }

    private void initDustParticles() {
        for (int i = 0; i < DUST_COUNT; i++) {
            dustX[i] = ((i * 0.61803398875) % 1.0);
            dustY[i] = ((i * 0.38196601125) % 1.0);
            dustR[i] = 0.8 + ((i * 7) % 10) * 0.14;
            dustSpeed[i] = 0.008 + (i % 6) * 0.003;
            dustAlpha[i] = (float) (0.14 + (i % 5) * 0.075);
            dustPhase[i] = i * 0.73;
        }
    }

    private void advanceDust(double dtSec) {
        dustClockSec += dtSec;
        for (int i = 0; i < DUST_COUNT; i++) {
            dustY[i] -= dustSpeed[i] * dtSec;
            dustX[i] += Math.sin(dustClockSec * 0.6 + dustPhase[i]) * 0.0035 * dtSec;
            if (dustY[i] < -0.02) {
                dustY[i] = 1.02;
                dustX[i] = (dustX[i] + 0.37) % 1.0;
            }
            if (dustX[i] < 0.0) {
                dustX[i] += 1.0;
            } else if (dustX[i] > 1.0) {
                dustX[i] -= 1.0;
            }
        }
    }

    static String[] route(String v) {
        String s = v == null ? "" : v.trim();
        if (s.isEmpty()) {
            return null;
        }
        if (PASSPORT.matcher(s).matches()) {
            return new String[]{"#7 Product Story Access", "passport code"};
        }
        if (SKU.matcher(s).matches()) {
            return new String[]{"#7 Product Story Access", "SKU"};
        }
        return new String[]{"#8 Product Catalogue & Search", "keyword"};
    }

    static boolean isDirectStoryQuery(String q) {
        if (q == null) {
            return false;
        }
        String t = q.trim();
        return PASSPORT.matcher(t).matches() || SKU.matcher(t).matches();
    }

    private void showAdminMenu() {
        JPopupMenu menu = new JPopupMenu();
        record Entry(String label, String card) {}
        List<Entry> items = List.of(
                new Entry("#1 Artisan Registry", MainFrame.CARD_ARTISANS),
                new Entry("#2 Product Registry", MainFrame.CARD_PRODUCTS),
                new Entry("#3 Craft Origins & Categories", MainFrame.CARD_ORIGINS),
                new Entry("#4 Artisan Stories", MainFrame.CARD_STORIES),
                new Entry("#5 / #6 Digital Identity & QR", MainFrame.CARD_QR),
                new Entry("#9 Sales & Product Records", MainFrame.CARD_SALES),
                new Entry("#10 Reports, Admin & Backup", MainFrame.CARD_ADMIN)
        );
        for (Entry item : items) {
            JMenuItem mi = new JMenuItem(item.label());
            mi.setFont(HomeFonts.regular(13f));
            mi.addActionListener(e -> onOpenCard.accept(item.card()));
            menu.add(mi);
        }
        menu.show(tabAdmin, 0, tabAdmin.getHeight() + 2);
    }

    private static int clamp(int lo, double v, int hi) {
        return (int) Math.max(lo, Math.min(hi, v));
    }

    private void computeMetrics() {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        hdr = h <= 620 ? 54 : 60;
        showFrames = false;
        frameW = 0;
        int pad = clamp(28, w * 0.036, 52);
        heroX = pad;

        h1Size = Math.max(34.0, Math.min(48.0, Math.min(w * 0.036, h * 0.060)));
        subSize = (float) Math.max(13.5, Math.min(15.5, w * 0.011));
        gapSub = clamp(8, h * 0.014, 14);
        gapBtn = clamp(14, h * 0.024, 22);
        h1LineH = (int) Math.round(h1Size * 1.04);
        subLineH = Math.round(subSize * 1.45f);

        Font hf = HomeFonts.serif((float) h1Size);
        Font sf = HomeFonts.regular(subSize);
        int btnH = 44;
        int total = 2 * h1LineH + gapSub + subLineH + gapBtn + btnH;
        int bottomMargin = clamp(26, h * 0.040, 38);
        blockTop = Math.max(hdr + 24, h - bottomMargin - total);
        btnTop = blockTop + total - btnH;

        float r = Math.max(
                HomeFonts.width(hf, "carries a ") + HomeFonts.width(HomeFonts.serifItalic((float) h1Size), "story."),
                Math.max(HomeFonts.width(hf, "Every craft"), HomeFonts.width(sf, subLine)));
        heroRight = heroX + r;
    }

    @Override
    public void doLayout() {
        computeMetrics();
        int w = getWidth();
        int h = getHeight();
        videoBg.setBounds(0, 0, w, h);
        heroOverlay.setBounds(0, 0, w, h);
        int pad = clamp(20, w * 0.026, 40);
        int brandGap = w < 1220 ? 12 : 24;
        int tabGap = 2;
        int gap = 10;

        int rightEdge = w - pad;
        Dimension ad = adminBtn.getPreferredSize();
        int m = adminBtn.margin();
        adminBtn.setBounds(rightEdge - ad.width + m, (hdr - 38) / 2 - m, ad.width, ad.height);
        int right = rightEdge - (ad.width - 2 * m) - gap;

        boolean wide = w >= 1180;
        brand.setShowTag(wide);
        int tabsW = measureVisibleTabsWidth(tabGap);
        int leftEnd = pad + brand.getPreferredSize().width + brandGap + tabsW;

        int minExpandedSearch = 160;
        Dimension pd = pill.getPreferredSize();
        boolean expandingOrOpen = search.isOpen() || search.currentWidth() > HomeSearchBox.H;
        boolean showPill = wide && (right - leftEnd) >= (pd.width + gap + (expandingOrOpen ? minExpandedSearch : HomeSearchBox.H) + gap);
        if (!showPill && wide) {
            brand.setShowTag(false);
            leftEnd = pad + brand.getPreferredSize().width + brandGap + tabsW;
            showPill = (right - leftEnd) >= (pd.width + gap + (expandingOrOpen ? minExpandedSearch : HomeSearchBox.H) + gap);
        }

        brand.setBounds(pad, 0, brand.getPreferredSize().width, hdr);
        int x = pad + brand.getWidth() + brandGap;
        for (HomeControls.NavTab t : new HomeControls.NavTab[]{tabHome, tabCatalogue, tabStory, tabAdmin}) {
            if (!t.isVisible()) {
                continue;
            }
            Dimension d = t.getPreferredSize();
            t.setBounds(x, 0, d.width, hdr);
            x += d.width + tabGap;
        }

        pill.setVisible(showPill);
        if (showPill) {
            pill.setBounds(right - pd.width, (hdr - pd.height) / 2, pd.width, pd.height);
            right -= pd.width + gap;
        } else {
            pill.setBounds(0, 0, 0, 0);
        }

        int maxAllowedSearch = Math.max(HomeSearchBox.H, right - x - gap);
        int desiredExpanded = Math.max(HomeSearchBox.H, Math.min(280, maxAllowedSearch));
        search.setExpandedWidth(desiredExpanded);
        int sw = Math.max(HomeSearchBox.H, Math.min(search.currentWidth(), maxAllowedSearch));
        int sx = Math.max(x + gap, right - sw);
        search.setVisible(true);
        search.setBounds(sx, (hdr - HomeSearchBox.H) / 2, sw, HomeSearchBox.H);

        if (hint.hasRoute()) {
            Dimension hd = hint.getPreferredSize();
            int hx = Math.max(pad, Math.min(sx + sw - hd.width, w - pad - hd.width));
            hint.setBounds(hx, hdr + 8, hd.width, hd.height);
            hint.setVisible(true);
        } else {
            hint.setVisible(false);
            hint.setBounds(0, 0, 0, 0);
        }
        if (videoToggleBtn.isVisible()) {
            Dimension vd = videoToggleBtn.getPreferredSize();
            int fx = clamp(20, w * 0.026, 40);
            int verW = Math.round(HomeFonts.width(HomeFonts.mono(11f), APP_VERSION));
            int vx = w - fx - verW - 14 - vd.width;
            int vy = h - clamp(26, h * 0.040, 38) - vd.height + 6;
            videoToggleBtn.setBounds(vx, vy, vd.width, vd.height);
        }
        positionButtons();
    }

    private int measureVisibleTabsWidth(int tabGap) {
        int total = 0;
        int count = 0;
        for (HomeControls.NavTab t : new HomeControls.NavTab[]{tabHome, tabCatalogue, tabStory, tabAdmin}) {
            if (!t.isVisible()) {
                continue;
            }
            if (count > 0) {
                total += tabGap;
            }
            total += t.getPreferredSize().width;
            count++;
        }
        return total;
    }

    private void positionButtons() {
        double p = Math.max(0.0, Math.min(1.0, (riseSec - 0.26) / 0.8));
        double ease = 1.0 - Math.pow(1.0 - p, 3.0);
        int dy = (int) Math.round(14.0 * (1.0 - ease));
        float a = (float) p;
        ctaExplore.setAlpha(a);
        ctaVerify.setAlpha(a);
        Dimension d1 = ctaExplore.getPreferredSize();
        Dimension d2 = ctaVerify.getPreferredSize();
        int m = ctaExplore.margin();
        ctaExplore.setBounds(heroX - m, btnTop - m + dy, d1.width, d1.height);
        ctaVerify.setBounds(heroX - m + d1.width - 2 * m + 14, btnTop - m + dy, d2.width, d2.height);
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            g.dispose();
            return;
        }
        if (blockTop == 0) {
            computeMetrics();
        }
        g.setColor(HomeArt.DEEP_NIGHT);
        g.fillRect(0, 0, w, h);
        if (!videoBg.isVideoReady()) {
            backdrop.paint(g, w, h, heroRight, hdr, FOOTER_H);
        }
        g.dispose();
    }

    /**
     * Lightweight transparent foreground layer positioned strictly above the JFXPanel video
     * background and below interactive Swing buttons/controls.
     */
    private final class HeroOverlay extends JComponent {

        HeroOverlay() {
            setOpaque(false);
            setFocusable(false);
        }

        @Override
        public boolean contains(int x, int y) {
            return false;
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            HomeFonts.aa(g);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) {
                g.dispose();
                return;
            }
            if (blockTop == 0) {
                computeMetrics();
            }
            boolean videoMode = videoBg.isVideoReady();
            double sc = Math.max(1.0, g.getTransform().getScaleX());
            if (chrome == null || chromeW != w || chromeH != h || chromeScale != sc || chromeVideoMode != videoMode) {
                buildChrome(w, h, sc, videoMode);
            }
            g.drawImage(chrome, 0, 0, w, h, null);
            if (!videoMode) {
                paintDust(g, w, h);
            }
            paintHero(g);
            g.dispose();
        }
    }

    private void paintDust(Graphics2D g0, int w, int h) {
        int top = hdr + 14;
        int spanH = Math.max(80, h - FOOTER_H - top);
        Graphics2D g = (Graphics2D) g0.create();
        g.setClip(0, top, w, spanH);
        for (int i = 0; i < DUST_COUNT; i++) {
            float dx = (float) (dustX[i] * w);
            float dy = (float) (top + dustY[i] * spanH);
            float r = (float) dustR[i];
            g.setColor(HomeArt.withAlpha(TibebTheme.HERITAGE_GOLD, dustAlpha[i] * 0.72));
            g.fill(new java.awt.geom.Ellipse2D.Float(dx - r, dy - r, r * 2f, r * 2f));
        }
        g.dispose();
    }

    private void buildChrome(int w, int h, double sc, boolean videoMode) {
        chromeW = w;
        chromeH = h;
        chromeScale = sc;
        chromeVideoMode = videoMode;
        chrome = new BufferedImage((int) Math.ceil(w * sc), (int) Math.ceil(h * sc), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = chrome.createGraphics();
        g.scale(sc, sc);
        HomeFonts.aa(g);

        int fx = clamp(20, w * 0.026, 40);
        int bottomY = h - clamp(26, h * 0.040, 38) - 10;

        if (videoMode) {
            // Pure unobstructed video center: soft top feather under header + light bottom readability gradient only
            g.setPaint(new LinearGradientPaint(
                    0, 0, 0, h,
                    new float[]{0f, 0.12f, 0.72f, 1f},
                    new Color[]{
                            HomeArt.rgba(10, 24, 18, .54),
                            HomeArt.rgba(10, 24, 18, 0),
                            HomeArt.rgba(10, 24, 18, 0),
                            HomeArt.rgba(10, 24, 18, .52)
                    }));
            g.fillRect(0, 0, w, h);

            float cx = heroX + 180f;
            float cy = blockTop + (btnTop - blockTop) / 2f + 20f;
            float rad = Math.max(260f, (float) h1Size * 4.8f);
            g.setPaint(new RadialGradientPaint(cx, cy, rad, new float[]{0f, 0.56f, 1f},
                    new Color[]{
                            HomeArt.rgba(10, 24, 18, .32),
                            HomeArt.rgba(10, 24, 18, .12),
                            HomeArt.rgba(10, 24, 18, 0)
                    }));
            g.fillRect(0, 0, w, h);
        } else {
            float cx = heroX + 220f;
            float cy = blockTop + (btnTop - blockTop) / 2f + 24f;
            float rad = Math.max(380f, (float) h1Size * 6.0f);
            g.setPaint(new RadialGradientPaint(cx, cy, rad, new float[]{0f, 0.58f, 1f},
                    new Color[]{
                            HomeArt.rgba(13, 31, 24, .54),
                            HomeArt.rgba(13, 31, 24, .22),
                            HomeArt.rgba(13, 31, 24, 0)
                    }));
            g.fillRect(0, 0, w, h);
        }

        // Clean translucent header feather (no border frame, no trim band, no red/yellow/green flag stripe)
        g.setPaint(new GradientPaint(0, 0, HomeArt.rgba(10, 24, 18, .62), 0, hdr + 12, HomeArt.rgba(10, 24, 18, 0)));
        g.fillRect(0, 0, w, hdr + 12);

        // Minimal corner status indicators cleanly inline without an opaque bottom bar
        g.setFont(HomeFonts.mono(11f));
        g.setColor(HomeArt.withAlpha(TibebTheme.IVORY, .62));
        FontMetrics fm2 = g.getFontMetrics();
        g.drawString(APP_VERSION, w - fx - fm2.stringWidth(APP_VERSION), bottomY);
        g.dispose();
    }

    private void paintHero(Graphics2D g0) {
        Graphics2D g = (Graphics2D) g0.create();
        int y = blockTop;
        float x = heroX;

        Rise r1 = rise(1);
        Font hf = HomeFonts.serif((float) h1Size);
        Font hi = HomeFonts.serifItalic((float) h1Size);
        g.setComposite(AlphaComposite.SrcOver.derive(r1.a()));
        FontMetrics fm = g.getFontMetrics(hf);
        float base1 = y + r1.dy() + (h1LineH - fm.getHeight()) / 2f + fm.getAscent();
        float base2 = base1 + h1LineH;
        crispText(g, "Every craft", hf, x, base1, TibebTheme.IVORY);
        crispText(g, "carries a ", hf, x, base2, TibebTheme.IVORY);
        crispText(g, "story.", hi, x + HomeFonts.width(hf, "carries a "), base2, TibebTheme.SOFT_GOLD);
        y += 2 * h1LineH + gapSub;

        Rise r2 = rise(2);
        g.setComposite(AlphaComposite.SrcOver.derive(r2.a()));
        Font sf = HomeFonts.regular(subSize);
        g.setFont(sf);
        FontMetrics sm = g.getFontMetrics();
        float by = y + r2.dy() + (subLineH - sm.getHeight()) / 2f + sm.getAscent();
        g.setColor(HomeArt.rgba(0, 0, 0, .55));
        g.drawString(subLine, x + 1, by + 1);
        g.setColor(HomeArt.withAlpha(TibebTheme.IVORY, 0.90));
        g.drawString(subLine, x, by);
        g.dispose();
    }

    private static void crispText(Graphics2D g, String s, Font f, float x, float y, Color c) {
        g.setFont(f);
        Composite old = g.getComposite();
        float base = old instanceof AlphaComposite ac ? ac.getAlpha() : 1f;
        g.setComposite(AlphaComposite.SrcOver.derive(base * 0.45f));
        g.setColor(HomeArt.DEEP_NIGHT);
        g.drawString(s, x + 1.5f, y + 2f);
        g.setComposite(old);
        g.setColor(c);
        g.drawString(s, x, y);
    }

    private record Rise(float a, int dy) {
    }

    private Rise rise(int i) {
        double[] delay = {0.0, 0.08, 0.16};
        double p = Math.max(0.0, Math.min(1.0, (riseSec - delay[i]) / 0.8));
        double ease = 1.0 - Math.pow(1.0 - p, 3.0);
        return new Rise((float) p, (int) Math.round(14.0 * (1.0 - ease)));
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(1320, 820);
    }
}
