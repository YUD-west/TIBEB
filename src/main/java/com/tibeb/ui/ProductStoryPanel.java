package com.tibeb.ui;

import com.tibeb.domain.Artisan;
import com.tibeb.domain.ArtisanStory;
import com.tibeb.domain.CraftCategory;
import com.tibeb.domain.CraftOrigin;
import com.tibeb.domain.DigitalIdentity;
import com.tibeb.domain.IdentityStatus;
import com.tibeb.domain.Product;
import com.tibeb.domain.ProductPassportView;
import com.tibeb.domain.ProductStatus;
import com.tibeb.service.ProductStoryAccessService;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Functionality #7: Visitor & Admin Offline Product Story Access and Passport Lookup.
 */
public class ProductStoryPanel extends JPanel implements TibebView {

    private final ProductStoryAccessService storyAccessService;
    private final Consumer<String> statusSink;

    final JTextField passportCodeField = new JTextField(18);
    final JTextField productSkuField = new JTextField(18);
    final JButton lookupPassportButton = TibebTheme.createPrimaryButton("Lookup by Passport Code");
    final JButton lookupSkuButton = TibebTheme.createGoldButton("Lookup by Product SKU");
    final JButton clearButton = TibebTheme.createSecondaryButton("Clear");

    final JLabel statusBanner = new JLabel("Enter a Passport Code (TIBEB-YYYY-NNNNNN), Product SKU (SKU-YYYY-NNNN), or open a product from Catalogue.");
    final JEditorPane detailPane = new JEditorPane("text/html", "");
    private long lookupGeneration;

    public ProductStoryPanel(ProductStoryAccessService storyAccessService, Consumer<String> statusSink) {
        this.storyAccessService = storyAccessService;
        this.statusSink = statusSink;

        setLayout(new BorderLayout(0, 12));
        setBackground(TibebTheme.IVORY);
        setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));

        JPanel top = new JPanel(new BorderLayout(0, 10));
        top.setOpaque(false);
        top.add(TibebTheme.createScreenTitle(
                "Product Story Access",
                "Functionality #7 — Offline digital identity, artisan heritage, cultural origin, and story narratives"),
                BorderLayout.NORTH);

        JPanel lookupCard = TibebTheme.createCardPanel("Passport & SKU Lookup");
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        bar.setOpaque(false);
        bar.add(new JLabel("Passport Code:"));
        bar.add(passportCodeField);
        bar.add(lookupPassportButton);
        bar.add(new JLabel("   Product SKU:"));
        bar.add(productSkuField);
        bar.add(lookupSkuButton);
        bar.add(clearButton);
        lookupCard.add(bar, BorderLayout.CENTER);
        top.add(lookupCard, BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);

        JPanel viewCard = TibebTheme.createCardPanel("Craft Passport & Heritage Narrative");
        statusBanner.setFont(TibebTheme.FONT_BOLD);
        statusBanner.setOpaque(true);
        statusBanner.setBackground(TibebTheme.WARM_PARCHMENT);
        statusBanner.setForeground(TibebTheme.FOREST_GREEN);
        statusBanner.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        viewCard.add(statusBanner, BorderLayout.NORTH);

        detailPane.setEditable(false);
        detailPane.setBackground(TibebTheme.CARD_WHITE);
        detailPane.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
        detailPane.setFont(TibebTheme.FONT_BODY);
        viewCard.add(TibebTheme.wrapScroll(detailPane), BorderLayout.CENTER);
        add(viewCard, BorderLayout.CENTER);

        lookupPassportButton.addActionListener(e -> lookupByPassportCode(passportCodeField.getText()));
        passportCodeField.addActionListener(e -> lookupByPassportCode(passportCodeField.getText()));
        lookupSkuButton.addActionListener(e -> lookupBySku(productSkuField.getText()));
        productSkuField.addActionListener(e -> lookupBySku(productSkuField.getText()));
        clearButton.addActionListener(e -> resetView());
    }

    @Override
    public void refreshData() {
        String code = passportCodeField.getText();
        String sku = productSkuField.getText();
        if (code != null && !code.isBlank()) {
            lookupByPassportCode(code);
        } else if (sku != null && !sku.isBlank()) {
            lookupBySku(sku);
        }
    }

    public void loadByProductId(long productId) {
        long gen = ++lookupGeneration;
        AsyncTaskRunner.run(this, "Loading product story",
                () -> storyAccessService.findByProductId(productId),
                opt -> {
                    if (gen == lookupGeneration) {
                        renderResult(opt);
                    }
                },
                statusSink,
                null);
    }

    public void lookupByPassportCode(String code) {
        long gen = ++lookupGeneration;
        AsyncTaskRunner.run(this, "Looking up passport code",
                () -> storyAccessService.findByPassportCode(code),
                opt -> {
                    if (gen == lookupGeneration) {
                        renderResult(opt);
                    }
                },
                statusSink,
                null);
    }

    public void lookupBySku(String sku) {
        long gen = ++lookupGeneration;
        AsyncTaskRunner.run(this, "Looking up product SKU",
                () -> storyAccessService.findByProductSku(sku),
                opt -> {
                    if (gen == lookupGeneration) {
                        renderResult(opt);
                    }
                },
                statusSink,
                null);
    }

    private void resetView() {
        lookupGeneration++;
        passportCodeField.setText("");
        productSkuField.setText("");
        statusBanner.setBackground(TibebTheme.WARM_PARCHMENT);
        statusBanner.setForeground(TibebTheme.FOREST_GREEN);
        statusBanner.setText("Enter a Passport Code (TIBEB-YYYY-NNNNNN), Product SKU (SKU-YYYY-NNNN), or open a product from Catalogue.");
        detailPane.setText("");
    }

    private void renderResult(Optional<ProductPassportView> optView) {
        if (optView.isEmpty()) {
            statusBanner.setBackground(TibebTheme.SOFT_GOLD);
            statusBanner.setForeground(TibebTheme.CHARCOAL_INK);
            statusBanner.setText("No matching product or digital passport was found for the entered code or SKU.");
            detailPane.setText("<html><body style='font-family:Segoe UI;color:#5C645E;padding:12px;'>"
                    + "Please verify the Passport Code (for example <code>TIBEB-2026-000001</code>) "
                    + "or Product SKU (for example <code>SKU-2026-0001</code>), or search in Product Catalogue &amp; Search."
                    + "</body></html>");
            return;
        }

        ProductPassportView v = optView.get();
        Product p = v.product();
        Artisan a = v.artisan();
        CraftOrigin o = v.craftOrigin();
        CraftCategory c = v.craftCategory();
        DigitalIdentity di = v.digitalIdentity();

        productSkuField.setText(p.getProductSku());
        passportCodeField.setText(di != null ? di.getPassportCode() : "");

        boolean revoked = di != null && di.getStatus() == IdentityStatus.REVOKED;
        boolean productArchived = p.getStatus() == ProductStatus.ARCHIVED;
        if (revoked) {
            statusBanner.setBackground(TibebTheme.CRIMSON_TINT);
            statusBanner.setForeground(TibebTheme.ALERT_CRIMSON);
            statusBanner.setText("PASSPORT REVOKED (" + di.getPassportCode()
                    + ") — Digital identity is revoked; historical craft record shown below.");
        } else if (productArchived || p.getStatus() == ProductStatus.UNAVAILABLE) {
            statusBanner.setBackground(TibebTheme.SOFT_GOLD);
            statusBanner.setForeground(TibebTheme.CHARCOAL_INK);
            statusBanner.setText("Product Status: " + p.getStatus().name()
                    + (di != null ? " | Passport: " + di.getPassportCode() + " (" + di.getStatus().name() + ")" : " | No Digital Passport Issued"));
        } else {
            statusBanner.setBackground(TibebTheme.MOSS_TINT);
            statusBanner.setForeground(TibebTheme.DEEP_MOSS);
            statusBanner.setText("ACTIVE PRODUCT — " + p.getName()
                    + (di != null ? " | Verified Passport: " + di.getPassportCode() : " | Passport Pending Issuance"));
        }

        StringBuilder html = new StringBuilder();
        html.append("<html><body style='font-family:Segoe UI;color:#1F2421;padding:10px;'>");
        html.append("<h2 style='color:#1B4332;margin-top:0;'>").append(TibebTheme.escapeHtml(p.getName())).append("</h2>");
        html.append("<p><b>SKU:</b> ").append(TibebTheme.escapeHtml(p.getProductSku()))
                .append(" &nbsp;|&nbsp; <b>Price:</b> ").append(TibebTheme.escapeHtml(p.getUnitPrice().toEtbFormatted()))
                .append(" &nbsp;|&nbsp; <b>Status:</b> ").append(p.getStatus().name()).append("</p>");
        html.append("<p><b>Materials:</b> ").append(TibebTheme.escapeHtml(p.getMaterials())).append("</p>");
        if (!p.getDescription().isBlank()) {
            html.append("<p><b>Description:</b> ").append(TibebTheme.escapeHtml(p.getDescription())).append("</p>");
        }

        html.append("<hr/><h3 style='color:#2D6A4F;'>Artisan Profile</h3>");
        html.append("<p><b>Name:</b> ").append(TibebTheme.escapeHtml(a.getFullName()))
                .append(" (<code>").append(TibebTheme.escapeHtml(a.getArtisanCode())).append("</code>)</p>");
        html.append("<p><b>Location:</b> ").append(TibebTheme.escapeHtml(
                a.getTownOrCommunity().isBlank() ? a.getRegion() : a.getTownOrCommunity() + ", " + a.getRegion()))
                .append(" &nbsp;|&nbsp; <b>Specialty:</b> ").append(TibebTheme.escapeHtml(a.getCraftSpecialty()))
                .append(" (").append(a.getYearsExperience()).append(" yrs)</p>");
        if (!a.getBackgroundBio().isBlank()) {
            html.append("<p><b>Biography:</b> ").append(TibebTheme.escapeHtml(a.getBackgroundBio())).append("</p>");
        }
        if (!a.getContactInfo().isBlank()) {
            html.append("<p><b>Contact Info:</b> ").append(TibebTheme.escapeHtml(a.getContactInfo())).append("</p>");
        }

        html.append("<hr/><h3 style='color:#2D6A4F;'>Craft Origin &amp; Cultural Heritage</h3>");
        html.append("<p><b>Category:</b> ").append(TibebTheme.escapeHtml(c.getName()))
                .append(" &nbsp;|&nbsp; <b>Origin:</b> ").append(TibebTheme.escapeHtml(o.getOriginName()))
                .append(" (").append(TibebTheme.escapeHtml(o.getRegion())).append(")</p>");
        if (!o.getCulturalBackground().isBlank()) {
            html.append("<p><b>Cultural Background:</b> ").append(TibebTheme.escapeHtml(o.getCulturalBackground())).append("</p>");
        }
        if (!o.getTraditionalTechniques().isBlank()) {
            html.append("<p><b>Traditional Techniques:</b> ").append(TibebTheme.escapeHtml(o.getTraditionalTechniques())).append("</p>");
        }

        html.append("<hr/><h3 style='color:#2D6A4F;'>Artisan Stories (").append(v.stories().size()).append(")</h3>");
        if (v.stories().isEmpty()) {
            html.append("<p style='color:#5C645E;'>No custom story records attached yet; origin cultural background applies as passport summary.</p>");
        } else {
            for (ArtisanStory st : v.stories()) {
                String scope = st.getProductId() != null ? "Product-Specific Story" : "Artisan Heritage Story";
                html.append("<div style='background:#FAF7F0;border:1px solid #DCD3C1;padding:8px;margin-bottom:8px;'>")
                        .append("<b>").append(TibebTheme.escapeHtml(st.getTitle())).append("</b>")
                        .append(" <span style='color:#5C645E;'>[").append(st.getStoryType().name())
                        .append(" &bull; ").append(scope).append("]</span><br/>")
                        .append("<p style='margin:4px 0 0 0;'>").append(TibebTheme.escapeHtml(st.getNarrative())).append("</p>")
                        .append("</div>");
            }
        }
        html.append("</body></html>");
        detailPane.setText(html.toString());
        detailPane.setCaretPosition(0);
    }
}
