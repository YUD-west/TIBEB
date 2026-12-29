package com.tibeb.ui.fx;

/**
 * Navigation routes in the TIBEB JavaFX desktop shell, preserving Visitor (#7, #8)
 * and Administrator (#1-#6, #9, #10) access boundaries.
 */
public enum FxRoute {
    HOME("home", "Home", "መነሻ", false, true),
    CATALOGUE("catalogue", "Catalogue", "ስብስብ", false, true),
    STORY("story", "Story Access", "ታሪክ ፍለጋ", false, false),
    ARTISANS("artisans", "Artisans", null, true, false),
    ORIGINS("origins", "Origins & Categories", null, true, false),
    PRODUCTS("products", "Products", null, true, false),
    STORIES("stories", "Artisan Stories", null, true, false),
    QR("qr", "Passports & QR", null, true, false),
    SALES("sales", "Sales Records", null, true, false),
    ADMIN("admin", "Admin & Reports", null, true, false);

    private final String id;
    private final String label;
    private final String geezLabel;
    private final boolean adminOnly;
    private final boolean topNavOnly;

    FxRoute(String id, String label, String geezLabel, boolean adminOnly, boolean topNavOnly) {
        this.id = id;
        this.label = label;
        this.geezLabel = geezLabel;
        this.adminOnly = adminOnly;
        this.topNavOnly = topNavOnly;
    }

    public String id() {
        return id;
    }

    public String label() {
        return label;
    }

    public String geezLabel() {
        return geezLabel;
    }

    public boolean isAdminOnly() {
        return adminOnly;
    }

    /**
     * Home and Catalogue render with top navigation only; other screens display the sidebar.
     */
    public boolean isTopNavOnly() {
        return topNavOnly;
    }
}
