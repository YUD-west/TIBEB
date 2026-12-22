package com.tibeb.ui;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.tibeb.app.AppContext;
import com.tibeb.domain.ArchivalStatus;
import com.tibeb.domain.DistributionChannel;
import com.tibeb.domain.ProductStatus;
import com.tibeb.domain.StoryType;
import com.tibeb.service.ReportGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.awt.AWTEvent;
import java.awt.Component;
import java.awt.Container;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.AWTEventListener;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end Phase 5 Swing EDT GUI integration tests covering Visitor Mode,
 * Admin Authentication, all 10 approved functionalities, QR decode, CSV export,
 * Option A lock feedback, and Backup/Restore session revalidation.
 */
class TibebGuiWorkflowsTest {

    @TempDir
    Path tempDir;

    @Test
    void fullTenFunctionalityDesktopWorkflowWorksEndToEndOnEdt() throws Exception {
        TibebTheme.install();
        Path dataDir = tempDir.resolve("tibeb-gui-db");
        List<String> capturedDialogs = new CopyOnWriteArrayList<>();

        AWTEventListener modalInterceptor = event -> {
            if (event instanceof WindowEvent we && we.getID() == WindowEvent.WINDOW_OPENED
                    && we.getWindow() instanceof JDialog dialog && dialog.isModal()) {
                JOptionPane pane = findOptionPane(dialog);
                if (pane != null) {
                    Object msg = pane.getMessage();
                    capturedDialogs.add(dialog.getTitle() + "::" + (msg == null ? "" : msg.toString()));
                    SwingUtilities.invokeLater(dialog::dispose);
                }
            }
        };
        Toolkit.getDefaultToolkit().addAWTEventListener(modalInterceptor, AWTEvent.WINDOW_EVENT_MASK);

        try (AppContext ctx = AppContext.open(dataDir)) {
            MainFrame[] holder = new MainFrame[1];
            SwingUtilities.invokeAndWait(() -> {
                MainFrame frame = new MainFrame(ctx);
                frame.setVisible(false);
                holder[0] = frame;
            });
            MainFrame frame = holder[0];
            try {
                // 1. Starts cleanly in Visitor Mode (Read-Only) on the offline TIBEB Landing screen
                onEdt(() -> {
                    assertEquals(MainFrame.CARD_HOME, frame.getCurrentCard());
                    assertFalse(frame.headerWrapper.isVisible());
                    assertFalse(frame.sidebar.isVisible());
                    assertFalse(frame.statusBar.isVisible());
                    assertEquals("Visitor Mode (Read-Only)", frame.homeLandingPanel().pill.getText());
                    assertEquals("First-Run Admin Setup", frame.homeLandingPanel().adminBtn.getText());
                    assertFalse(frame.homeLandingPanel().tabAdmin.isVisible());
                    frame.homeLandingPanel().ctaExplore.doClick();
                });

                // Entering Catalogue (#8) reveals outer shell chrome and loads taxonomy cleanly
                waitUntil(() -> MainFrame.CARD_CATALOGUE.equals(frame.getCurrentCard())
                        && frame.cataloguePanel().categoryCombo.getItemCount() > 0, "Catalogue initial load");
                onEdt(() -> {
                    assertEquals(MainFrame.CARD_CATALOGUE, frame.getCurrentCard());
                    assertTrue(frame.headerWrapper.isVisible());
                    assertTrue(frame.sidebar.isVisible());
                    assertTrue(frame.statusBar.isVisible());
                    assertEquals("Visitor Mode (Read-Only)", frame.modePillLabel.getText());
                    assertFalse(frame.adminNavSection.isVisible());
                    assertTrue(frame.setupAdminButton.isVisible());
                    assertFalse(frame.signInButton.isVisible());
                });

                // 2. First-run Admin creation & Login (#10) + Policy check via AuthService / syncSessionUi
                ctx.authService().createFirstAdministrator(
                        "AdminLead", "Almaz Mekonnen", "addis_ababa_tibeb_2026".toCharArray());
                ctx.authService().login("AdminLead", "addis_ababa_tibeb_2026".toCharArray());
                onEdt(frame::syncSessionUi);
                onEdt(() -> {
                    assertTrue(frame.modePillLabel.getText().contains("Almaz Mekonnen"));
                    assertTrue(frame.adminNavSection.isVisible());
                    assertTrue(frame.visitorModeButton.isVisible());
                    assertTrue(frame.homeLandingPanel().tabAdmin.isVisible());
                    assertTrue(frame.homeLandingPanel().pill.getText().contains("Almaz Mekonnen"));
                    assertEquals("Return to Visitor Mode", frame.homeLandingPanel().adminBtn.getText());
                });

                // 3. Functionality #10 (Category) & #3 (Craft Origin) via OriginsAndCategoriesPanel
                OriginsAndCategoriesPanel origins = frame.originsPanel();
                onEdt(() -> frame.showCard(MainFrame.CARD_ORIGINS));
                waitUntil(() -> origins.categoryModel.getRowCount() >= 9, "Categories loaded");

                onEdt(() -> {
                    origins.categoryNameField.setText("Handspun Gold Silk");
                    origins.categoryDescArea.setText("Fine handspun ceremonial silk-cotton weave");
                    origins.categoryAddButton.doClick();
                });
                waitUntil(() -> containsRowText(origins.categoryModel, "Handspun Gold Silk"), "Added category in table");

                onEdt(() -> {
                    selectComboBySubstring(origins.originCategoryCombo, "Handspun Gold Silk");
                    origins.originNameField.setText("Gondar Heritage Guild");
                    origins.originRegionField.setText("Amhara");
                    origins.originCulturalArea.setText("Centuries-old ceremonial loom craft");
                    origins.originTechniqueArea.setText("Backstrap & treadle shuttle weaving");
                    origins.originCreateButton.doClick();
                });
                waitUntil(() -> containsRowText(origins.originModel, "Gondar Heritage Guild"), "Created origin in table");

                // 4. Functionality #1 (ArtisansPanel): code suggestion + registration + archive/reactivate
                ArtisansPanel artisans = frame.artisansPanel();
                onEdt(() -> frame.showCard(MainFrame.CARD_ARTISANS));
                onEdt(() -> artisans.suggestCodeButton.doClick());
                waitUntil(() -> !artisans.codeField.getText().isBlank(), "Suggested artisan code");

                onEdt(() -> {
                    artisans.fullNameField.setText("Bekele Tadesse");
                    artisans.regionField.setText("Amhara");
                    artisans.townField.setText("Gondar");
                    artisans.specialtyField.setText("Royal Tibeb Weaving");
                    artisans.yearsSpinner.setValue(18);
                    artisans.contactField.setText("+251-58-111-0000");
                    artisans.bioArea.setText("Master weaver preserving traditional border motifs.");
                    artisans.registerButton.doClick();
                });
                waitUntil(() -> containsRowText(artisans.tableModel, "Bekele Tadesse"), "Registered artisan in table");

                // Backup checkpoint #1 before second admin creation (to test post-restore session revalidation)
                Path earlyBackup = tempDir.resolve("early-backup.db");
                AdminReportsPanel adminPanel = frame.adminReportsPanel();
                onEdt(() -> adminPanel.createBackupToPath(earlyBackup, false));
                waitUntil(() -> frame.statusBarLabel.getText().contains("Creating WAL-safe backup complete.")
                        && Files.exists(earlyBackup), "Early WAL backup created");

                // 5. Functionality #2 (ProductsPanel): SKU suggest + product registration
                ProductsPanel products = frame.productsPanel();
                onEdt(() -> frame.showCard(MainFrame.CARD_PRODUCTS));
                waitUntil(() -> products.artisanCombo.getItemCount() >= 1 && products.originCombo.getItemCount() >= 1,
                        "Product dropdowns loaded");
                onEdt(() -> products.suggestSkuButton.doClick());
                waitUntil(() -> !products.skuField.getText().isBlank(), "Suggested product SKU");

                String[] capturedSku = new String[1];
                onEdt(() -> {
                    capturedSku[0] = products.skuField.getText();
                    selectComboBySubstring(products.artisanCombo, "Bekele Tadesse");
                    selectComboBySubstring(products.originCombo, "Gondar Heritage Guild");
                    products.nameField.setText("Royal Shemma Kemis");
                    products.materialsField.setText("Organic cotton, gold tibeb thread");
                    products.unitPriceField.setText("4500.00");
                    products.statusCombo.setSelectedItem(ProductStatus.ACTIVE);
                    products.descArea.setText("Ceremonial handwoven dress");
                    products.registerButton.doClick();
                });
                waitUntil(() -> containsRowText(products.tableModel, "Royal Shemma Kemis"), "Registered product in table");

                // 6. Functionality #4 (ArtisanStoriesPanel): create product-linked story
                ArtisanStoriesPanel stories = frame.storiesPanel();
                onEdt(() -> frame.showCard(MainFrame.CARD_STORIES));
                waitUntil(() -> stories.artisanCombo.getItemCount() >= 1, "Story artisan combo loaded");
                onEdt(() -> {
                    selectComboBySubstring(stories.artisanCombo, "Bekele Tadesse");
                    selectComboBySubstring(stories.productCombo, "Royal Shemma Kemis");
                    stories.titleField.setText("Golden Border Heritage");
                    stories.storyTypeCombo.setSelectedItem(StoryType.HERITAGE);
                    stories.narrativeArea.setText("Woven over three weeks using ancestral diamond loom patterns.");
                    stories.createButton.doClick();
                });
                waitUntil(() -> containsRowText(stories.tableModel, "Golden Border Heritage"), "Created story in table");

                // Option A test through UI: changing Artisan on product after linked story exists triggers conflict dialog
                onEdt(() -> {
                    // Register a second artisan cleanly via service for swap test
                    ctx.artisanService().registerArtisan(new com.tibeb.domain.Artisan(
                            null, "", "Tigist Alemu", "Tigray", "Axum", "Embroidery", 9, "", "",
                            ArchivalStatus.ACTIVE, null, null));
                    frame.showCard(MainFrame.CARD_PRODUCTS);
                });
                waitUntil(() -> products.artisanCombo.getItemCount() >= 2, "Second artisan loaded in product combo");
                int beforeDialogs = capturedDialogs.size();
                onEdt(() -> {
                    selectTableRowByText(products.table, "Royal Shemma Kemis");
                    selectComboBySubstring(products.artisanCombo, "Tigist Alemu");
                    products.updateButton.doClick();
                });
                waitUntil(() -> capturedDialogs.size() > beforeDialogs, "Option A conflict dialog captured");
                assertTrue(capturedDialogs.getLast().contains("Business Rule / Conflict"));

                // 7. Functionalities #5 & #6 (DigitalIdentityQrPanel): Issue, QR preview, PNG decode, Staleness, Refresh
                DigitalIdentityQrPanel qr = frame.qrPanel();
                onEdt(() -> frame.showCard(MainFrame.CARD_QR));
                waitUntil(() -> containsRowText(qr.tableModel, "Royal Shemma Kemis"), "QR table loaded");
                onEdt(() -> {
                    selectTableRowByText(qr.table, "Royal Shemma Kemis");
                    qr.issueButton.doClick();
                });
                waitUntil(() -> !qr.payloadArea.getText().isBlank() && qr.qrImageLabel.getIcon() != null,
                        "Passport issued and QR preview rendered");

                String issuedPayload = onEdtGet(() -> qr.payloadArea.getText());
                assertTrue(issuedPayload.contains("Royal Shemma Kemis"));
                assertTrue(issuedPayload.contains("Bekele Tadesse"));
                long issuedProductId = onEdtGet(() -> ((Number) qr.tableModel.getValueAt(0, 0)).longValue());

                Path qrPng = tempDir.resolve("royal-kemis-passport.png");
                onEdt(() -> qr.exportPngToPath(issuedProductId, qrPng, false));
                waitUntil(() -> frame.statusBarLabel.getText().contains("Exporting QR PNG label complete.")
                        && Files.exists(qrPng), "QR PNG exported");
                BufferedImage readImg = ImageIO.read(qrPng.toFile());
                assertNotNull(readImg);
                String decodedText = decodeQr(readImg);
                assertEquals(issuedPayload, decodedText);

                // Mutate product materials via ProductsPanel -> QR panel displays STALE -> Refresh returns to CURRENT
                onEdt(() -> frame.showCard(MainFrame.CARD_PRODUCTS));
                waitUntil(() -> products.artisanCombo.getSelectedItem() instanceof ComboItem<?> ci
                        && ci.label().contains("Bekele Tadesse"), "Products panel synced back to DB state");
                onEdt(() -> {
                    selectTableRowByText(products.table, "Royal Shemma Kemis");
                    products.materialsField.setText("Aged organic cotton, 24k gold thread");
                    products.updateButton.doClick();
                });
                waitUntil(() -> containsRowText(products.tableModel, "24k gold thread"), "Product materials updated");

                onEdt(() -> frame.showCard(MainFrame.CARD_QR));
                waitUntil(() -> containsRowText(qr.tableModel, "STALE"), "Staleness badge detected");
                onEdt(() -> {
                    selectTableRowByText(qr.table, "Royal Shemma Kemis");
                    qr.refreshSnapshotButton.doClick();
                });
                waitUntil(() -> containsRowText(qr.tableModel, "CURRENT"), "Snapshot refreshed to CURRENT");

                // 8. Functionality #9 (SalesPanel): record 2 sales, verify calculated total, void 1 sale -> [VOIDED]
                SalesPanel sales = frame.salesPanel();
                onEdt(() -> frame.showCard(MainFrame.CARD_SALES));
                waitUntil(() -> sales.productCombo.getItemCount() >= 1, "Active products loaded in Sales");

                onEdt(() -> {
                    sales.suggestRefButton.doClick();
                });
                waitUntil(() -> !sales.saleRefField.getText().isBlank(), "Suggested sale reference");
                onEdt(() -> {
                    sales.quantitySpinner.setValue(2);
                    sales.unitPriceField.setText("4500.00");
                    assertEquals("9,000.00 ETB", sales.totalPreviewLabel.getText());
                    sales.artisanEarningField.setText("6500.00");
                    sales.channelCombo.setSelectedItem(DistributionChannel.TOURIST);
                    sales.destinationField.setText("Addis Heritage Boutique");
                    sales.notesArea.setText("Direct atelier sale");
                    sales.recordSaleButton.doClick();
                });
                waitUntil(() -> sales.ledgerModel.getRowCount() == 1, "First sale recorded");

                // Record second sale and void it
                onEdt(() -> {
                    sales.quantitySpinner.setValue(1);
                    sales.unitPriceField.setText("4500.00");
                    sales.artisanEarningField.setText("3000.00");
                    sales.recordSaleButton.doClick();
                });
                waitUntil(() -> sales.ledgerModel.getRowCount() == 2, "Second sale recorded");
                long secondSaleId = onEdtGet(() -> ((Number) sales.ledgerModel.getValueAt(0, 0)).longValue());
                onEdt(() -> sales.voidSaleWithReason(secondSaleId, "Customer cancelled before pickup"));
                waitUntil(() -> containsRowText(sales.ledgerModel, "[VOIDED]"), "Voided sale marker shown in ledger");

                // 9. Functionalities #8 & #7 (Visitor Catalogue Search & Story Access)
                onEdt(() -> frame.visitorModeButton.doClick());
                onEdt(() -> {
                    assertTrue(ctx.authService().getCurrentAdmin().isEmpty());
                    assertFalse(frame.adminNavSection.isVisible());
                    assertEquals(MainFrame.CARD_CATALOGUE, frame.getCurrentCard());
                });

                CataloguePanel cat = frame.cataloguePanel();
                onEdt(() -> {
                    cat.keywordField.setText("Shemma");
                    cat.searchButton.doClick();
                });
                waitUntil(() -> cat.tableModel.getRowCount() == 1, "Visitor catalogue filter returned 1 match");
                onEdt(() -> {
                    cat.table.setRowSelectionInterval(0, 0);
                    cat.openStoryButton.doClick();
                });
                waitUntil(() -> MainFrame.CARD_STORY.equals(frame.getCurrentCard())
                        && frame.productStoryPanel().detailPane.getText().contains("Golden Border Heritage"),
                        "Opened Product Story Access (#7) cleanly from Catalogue");
                String storyHtml = onEdtGet(() -> frame.productStoryPanel().detailPane.getText())
                        .replaceAll("\\s+", " ");
                assertTrue(storyHtml.contains("Bekele Tadesse"));
                assertTrue(storyHtml.contains("Gondar Heritage Guild"));

                // Verify HomeLandingPanel smart search routes keywords to #8 and passport codes directly to #7
                assertTrue(HomeLandingPanel.isDirectStoryQuery("TIBEB-2026-000001"));
                assertTrue(HomeLandingPanel.isDirectStoryQuery("SKU-2026-0001"));
                assertFalse(HomeLandingPanel.isDirectStoryQuery("Shemma"));
                assertTrue(HomeVideoCatalog.resolvePrimaryVideoUri().isPresent());
                assertTrue(HomeVideoCatalog.resolvePrimaryVideoUri().get().endsWith("tibeb-bg-1080.mp4"));

                // Verify live JavaFX MediaPlayer background initializes, scales, exposes Pause/Play, and cleans up cleanly
                onEdt(() -> {
                    frame.showCard(MainFrame.CARD_HOME);
                    frame.homeLandingPanel().startAnimation();
                });
                waitUntil(() -> frame.homeLandingPanel().isVideoBackgroundReady()
                        && frame.homeLandingPanel().videoToggleBtn.isVisible(),
                        "Offline 1080p MP4 homepage background ready in MediaPlayer");
                onEdt(() -> {
                    frame.homeLandingPanel().videoToggleBtn.doClick();
                    assertEquals("Play Video", frame.homeLandingPanel().videoToggleBtn.getText());
                    frame.homeLandingPanel().videoToggleBtn.doClick();
                    assertEquals("Pause Video", frame.homeLandingPanel().videoToggleBtn.getText());
                    frame.homeLandingPanel().stopAnimation();
                });

                onEdt(() -> {
                    frame.showCard(MainFrame.CARD_HOME);
                    assertFalse(frame.headerWrapper.isVisible());
                    frame.homeLandingPanel().search.field.setText("Shemma");
                    frame.homeLandingPanel().search.field.postActionEvent();
                });
                waitUntil(() -> MainFrame.CARD_CATALOGUE.equals(frame.getCurrentCard())
                        && cat.tableModel.getRowCount() == 1,
                        "Home keyword search routed cleanly to Catalogue (#8)");

                String issuedPassportCode = java.util.Arrays.stream(issuedPayload.split("\\R"))
                        .filter(s -> s.startsWith("Passport ID: "))
                        .map(s -> s.substring("Passport ID: ".length()).trim())
                        .findFirst()
                        .orElseThrow();
                onEdt(() -> {
                    frame.showCard(MainFrame.CARD_HOME);
                    frame.homeLandingPanel().search.field.setText(issuedPassportCode);
                    frame.homeLandingPanel().search.field.postActionEvent();
                });
                waitUntil(() -> MainFrame.CARD_STORY.equals(frame.getCurrentCard())
                        && frame.productStoryPanel().detailPane.getText().contains("Bekele Tadesse"),
                        "Home passport-code search routed cleanly to Product Story Access (#7)");

                // 10. Functionality #10 (Reports, CSV Export, Account Creation, Restore Session Revalidation)
                ctx.authService().login("AdminLead", "addis_ababa_tibeb_2026".toCharArray());
                onEdt(() -> {
                    frame.syncSessionUi();
                    frame.showCard(MainFrame.CARD_ADMIN);
                });
                waitUntil(() -> adminPanel.adminModel.getRowCount() == 1 && adminPanel.reportModel.getRowCount() >= 1,
                        "Admin reports & accounts loaded");

                // Run Sales & Earnings Report & export CSV
                onEdt(() -> {
                    selectComboBySubstring(adminPanel.generatorCombo, "Sales & Earnings");
                    adminPanel.generateReportButton.doClick();
                });
                waitUntil(() -> adminPanel.reportModel.getRowCount() == 2
                        && adminPanel.summaryArea.getText().contains("Voided"),
                        "Sales & Earnings Report rendered with recorded and voided totals");

                Path csvOut = tempDir.resolve("sales-report.csv");
                ReportGenerator<?> salesGen = ctx.reportService().getGenerators().stream()
                        .filter(g -> g.getReportTitle().contains("Sales"))
                        .findFirst().orElseThrow();
                onEdt(() -> adminPanel.exportCsvToPath(salesGen, csvOut, false));
                waitUntil(() -> frame.statusBarLabel.getText().contains("Exporting CSV report complete.")
                        && Files.exists(csvOut), "CSV report exported");
                String csvText = Files.readString(csvOut, StandardCharsets.UTF_8);
                assertTrue(csvText.contains("Royal Shemma Kemis"));
                assertTrue(csvText.contains("[VOIDED]"));

                // Create AdminTwo, switch session to AdminTwo, then restore earlyBackup -> AdminTwo missing -> returns to Visitor Mode!
                onEdt(() -> {
                    adminPanel.newUsernameField.setText("AdminTwo");
                    adminPanel.newFullNameField.setText("Dawit Bekele");
                    adminPanel.newPasswordField.setText("lalibela_cross_heritage_2026");
                    adminPanel.confirmPasswordField.setText("lalibela_cross_heritage_2026");
                    adminPanel.createAdminButton.doClick();
                });
                waitUntil(() -> containsRowText(adminPanel.adminModel, "AdminTwo"), "Second admin created");

                ctx.authService().logout();
                ctx.authService().login("AdminTwo", "lalibela_cross_heritage_2026".toCharArray());
                onEdt(frame::syncSessionUi);
                assertTrue(onEdtGet(() -> frame.modePillLabel.getText()).contains("Dawit Bekele"));

                onEdt(() -> adminPanel.restoreBackupFromPath(earlyBackup, false));
                waitUntil(() -> ctx.authService().getCurrentAdmin().isEmpty()
                        && "Visitor Mode (Read-Only)".equals(frame.modePillLabel.getText()),
                        "Post-restore session revalidation cleared missing admin to Visitor Mode");
                assertFalse(onEdtGet(() -> frame.adminNavSection.isVisible()));
                waitUntil(() -> frame.statusBarLabel.getText().contains("Loading catalogue filters & results complete."),
                        "Post-restore Visitor catalogue reload finished");
            } finally {
                onEdt(frame::dispose);
                Thread.sleep(100);
            }
        } finally {
            Toolkit.getDefaultToolkit().removeAWTEventListener(modalInterceptor);
        }
    }

    @Test
    void authDialogsEnforcePolicyLockoutAndPasswordChangeCleanly() throws Exception {
        TibebTheme.install();
        Path dataDir = tempDir.resolve("tibeb-auth-dialogs");
        List<String> capturedDialogs = new CopyOnWriteArrayList<>();

        AWTEventListener modalInterceptor = event -> {
            if (event instanceof WindowEvent we && we.getID() == WindowEvent.WINDOW_OPENED
                    && we.getWindow() instanceof JDialog dialog && dialog.isModal()) {
                JOptionPane pane = findOptionPane(dialog);
                if (pane != null) {
                    Object msg = pane.getMessage();
                    capturedDialogs.add(dialog.getTitle() + "::" + (msg == null ? "" : msg.toString()));
                    SwingUtilities.invokeLater(dialog::dispose);
                }
            }
        };
        Toolkit.getDefaultToolkit().addAWTEventListener(modalInterceptor, AWTEvent.WINDOW_EVENT_MASK);

        try (AppContext ctx = AppContext.open(dataDir)) {
            List<String> statuses = new CopyOnWriteArrayList<>();

            // 1. FirstAdminSetupDialog non-blocking validation & creation
            AuthDialogs.FirstAdminSetupDialog[] setupBox = new AuthDialogs.FirstAdminSetupDialog[1];
            onEdt(() -> {
                AuthDialogs.FirstAdminSetupDialog d = new AuthDialogs.FirstAdminSetupDialog(
                        null, ctx.authService(), statuses::add);
                d.setModalityType(java.awt.Dialog.ModalityType.MODELESS);
                d.setVisible(true);
                setupBox[0] = d;
            });
            AuthDialogs.FirstAdminSetupDialog setup = setupBox[0];
            try {
                onEdt(() -> {
                    setup.usernameField.setText("FirstAdmin");
                    setup.fullNameField.setText("Hanna Kebede");
                    setup.passwordField.setText("short_pw");
                    setup.confirmField.setText("short_pw");
                    setup.submitButton.doClick();
                });
                waitUntil(() -> capturedDialogs.stream().anyMatch(s -> s.contains("Validation Error")),
                        "Short password validation dialog shown");

                onEdt(() -> {
                    setup.passwordField.setText("ethiopian_woven_heritage_2026");
                    setup.confirmField.setText("ethiopian_woven_heritage_2026");
                    setup.submitButton.doClick();
                });
                waitUntil(() -> ctx.authService().getCurrentAdmin().isPresent(),
                        "FirstAdminSetupDialog created and authenticated admin");
                assertEquals("FirstAdmin", ctx.authService().getCurrentAdmin().orElseThrow().username());
            } finally {
                onEdt(setup::dispose);
            }

            // 2. Logout + AdminLoginDialog + ChangePasswordDialog
            ctx.authService().logout();
            assertTrue(ctx.authService().getCurrentAdmin().isEmpty());

            AuthDialogs.AdminLoginDialog[] loginBox = new AuthDialogs.AdminLoginDialog[1];
            onEdt(() -> {
                AuthDialogs.AdminLoginDialog d = new AuthDialogs.AdminLoginDialog(
                        null, ctx.authService(), statuses::add);
                d.setModalityType(java.awt.Dialog.ModalityType.MODELESS);
                d.setVisible(true);
                loginBox[0] = d;
            });
            AuthDialogs.AdminLoginDialog loginDlg = loginBox[0];
            try {
                int before = capturedDialogs.size();
                onEdt(() -> {
                    loginDlg.usernameField.setText("FirstAdmin");
                    loginDlg.passwordField.setText("wrong_password_123");
                    loginDlg.signInButton.doClick();
                });
                waitUntil(() -> capturedDialogs.size() > before, "Invalid login alert shown");
                assertEquals(0, onEdtGet(() -> loginDlg.passwordField.getPassword().length));

                onEdt(() -> {
                    loginDlg.usernameField.setText("FirstAdmin");
                    loginDlg.passwordField.setText("ethiopian_woven_heritage_2026");
                    loginDlg.signInButton.doClick();
                });
                waitUntil(() -> ctx.authService().getCurrentAdmin().isPresent(), "AdminLoginDialog signed in");
            } finally {
                onEdt(loginDlg::dispose);
            }

            AuthDialogs.ChangePasswordDialog[] cpBox = new AuthDialogs.ChangePasswordDialog[1];
            onEdt(() -> {
                AuthDialogs.ChangePasswordDialog d = new AuthDialogs.ChangePasswordDialog(
                        null, ctx.authService(), statuses::add, () -> {});
                d.setModalityType(java.awt.Dialog.ModalityType.MODELESS);
                d.setVisible(true);
                cpBox[0] = d;
            });
            AuthDialogs.ChangePasswordDialog cpDlg = cpBox[0];
            try {
                onEdt(() -> {
                    cpDlg.currentField.setText("ethiopian_woven_heritage_2026");
                    cpDlg.newField.setText("lalibela_rock_church_2026");
                    cpDlg.confirmField.setText("lalibela_rock_church_2026");
                    cpDlg.updateButton.doClick();
                });
                waitUntil(() -> cpDlg.succeeded, "ChangePasswordDialog updated password");
            } finally {
                onEdt(cpDlg::dispose);
            }

            ctx.authService().logout();
            assertEquals("FirstAdmin", ctx.authService()
                    .login("FirstAdmin", "lalibela_rock_church_2026".toCharArray()).username());
            Thread.sleep(50);
        } finally {
            Toolkit.getDefaultToolkit().removeAWTEventListener(modalInterceptor);
        }
    }

    private static void onEdt(Runnable action) throws Exception {
        if (SwingUtilities.isEventDispatchThread()) {
            action.run();
        } else {
            SwingUtilities.invokeAndWait(action);
        }
    }

    private static <T> T onEdtGet(java.util.concurrent.Callable<T> supplier) throws Exception {
        List<T> box = new ArrayList<>(1);
        SwingUtilities.invokeAndWait(() -> {
            try {
                box.add(supplier.call());
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });
        return box.getFirst();
    }

    private static void waitUntil(BooleanSupplier condition, String description) throws Exception {
        long deadline = System.currentTimeMillis() + 12_000L;
        while (System.currentTimeMillis() < deadline) {
            boolean ok = onEdtGet(condition::getAsBoolean);
            if (ok) {
                return;
            }
            Thread.sleep(30);
        }
        fail("Timed out waiting for: " + description);
    }

    private static boolean containsRowText(javax.swing.table.DefaultTableModel model, String needle) {
        for (int r = 0; r < model.getRowCount(); r++) {
            for (int c = 0; c < model.getColumnCount(); c++) {
                Object v = model.getValueAt(r, c);
                if (v != null && v.toString().contains(needle)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void selectTableRowByText(javax.swing.JTable table, String needle) {
        for (int r = 0; r < table.getRowCount(); r++) {
            for (int c = 0; c < table.getColumnCount(); c++) {
                Object v = table.getValueAt(r, c);
                if (v != null && v.toString().contains(needle)) {
                    table.setRowSelectionInterval(r, r);
                    return;
                }
            }
        }
        fail("Table row not found containing: " + needle);
    }

    private static <T> void selectComboBySubstring(JComboBox<ComboItem<T>> combo, String needle) {
        for (int i = 0; i < combo.getItemCount(); i++) {
            ComboItem<T> item = combo.getItemAt(i);
            if (item != null && item.label() != null && item.label().contains(needle)) {
                combo.setSelectedIndex(i);
                return;
            }
        }
        fail("Combo item not found containing: " + needle);
    }

    private static JOptionPane findOptionPane(Container root) {
        for (Component comp : root.getComponents()) {
            if (comp instanceof JOptionPane op) {
                return op;
            }
            if (comp instanceof Container child) {
                JOptionPane found = findOptionPane(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static String decodeQr(BufferedImage image) throws Exception {
        int[] pixels = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
        RGBLuminanceSource source = new RGBLuminanceSource(image.getWidth(), image.getHeight(), pixels);
        BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(source));
        Map<DecodeHintType, Object> hints = new EnumMap<>(DecodeHintType.class);
        hints.put(DecodeHintType.CHARACTER_SET, StandardCharsets.UTF_8.name());
        return new QRCodeReader().decode(bitmap, hints).getText();
    }
}
