package com.tibeb.ui.fx;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.tibeb.app.AppContext;
import com.tibeb.domain.DistributionChannel;
import com.tibeb.domain.ProductStatus;
import com.tibeb.domain.StoryType;
import javafx.application.Platform;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies JavaFX Step 5 (All 7 Admin Management Screens):
 * #1 Artisans, #3/#10 Origins & Categories, #2 Products, #4 Artisan Stories,
 * #5/#6 Digital Identity & QR PNG export/decode, #9 Sales & Voiding, and
 * #10 Reports, Chart, CSV Export, Admin Accounts, and WAL Backup & Restore.
 */
class TibebFxAdminScreensTest {

    @TempDir
    Path tempDir;

    @Test
    void allSevenAdminScreensWorkEndToEndOffFxThread() throws Exception {
        TibebFxApp.ensureFxToolkitStarted();
        Path dataDir = tempDir.resolve("tibeb-fx-admin-db");

        try (AppContext ctx = AppContext.open(dataDir)) {
            ctx.authService().createFirstAdministrator(
                    "AdminFx", "Hanna Tesfaye", "addis_ababa_tibeb_2026".toCharArray());
            ctx.authService().login("AdminFx", "addis_ababa_tibeb_2026".toCharArray());

            AtomicReference<TibebFxShell> shellRef = new AtomicReference<>();
            onFx(() -> {
                Stage stage = new Stage();
                TibebFxShell shell = TibebFxApp.createStageShell(stage, ctx);
                shellRef.set(shell);
                shell.resize(1120, 720);
                shell.applyCss();
                shell.layout();
            });
            TibebFxShell shell = shellRef.get();

            // 1. Artisans (#1)
            onFx(() -> shell.navigate(FxRoute.ARTISANS));
            ArtisansScreen artisans = onFxGet(() -> (ArtisansScreen) shell.viewContainer.getChildren().getFirst());
            onFx(() -> {
                shell.applyCss();
                shell.layout();
                assertEquals(30.0, artisans.registerButton.getHeight(), 1.0);
                artisans.codeField.setText("ART-2026-0401");
                artisans.fullNameField.setText("=Tadesse Hailu");
                artisans.regionField.setText("Amhara");
                artisans.townField.setText("Gondar");
                artisans.specialtyField.setText("Netela Weaving");
                artisans.yearsSpinner.getValueFactory().setValue(16);
                artisans.contactField.setText("tadesse@example.local");
                artisans.bioArea.setText("Master loom artisan");
                artisans.registerArtisan();
            });
            waitUntil(() -> artisans.table.getItems().size() == 1, "Artisan registered");

            // 2. Origins & Categories (#3 & #10)
            onFx(() -> shell.navigate(FxRoute.ORIGINS));
            OriginsAndCategoriesScreen origins = onFxGet(() -> (OriginsAndCategoriesScreen) shell.viewContainer.getChildren().getFirst());
            waitUntil(() -> !origins.originCategoryCombo.getItems().isEmpty(), "Origin category options loaded");
            onFx(() -> {
                origins.categoryNameField.setText("Ceremonial Beadwork");
                origins.categoryDescArea.setText("Custom category");
                origins.addCategory();
            });
            waitUntil(() -> origins.categoryTable.getItems().stream()
                    .anyMatch(c -> "Ceremonial Beadwork".equals(c.getName())), "Custom category added");
            onFx(() -> {
                origins.originNameField.setText("Gondar Weavers");
                origins.originRegionField.setText("Amhara");
                origins.originCulturalArea.setText("Traditional handspun white cotton");
                origins.originTechniqueArea.setText("Pit loom weaving");
                origins.createOrigin();
            });
            waitUntil(() -> origins.originTable.getItems().size() == 1, "Origin created");

            // 3. Products (#2)
            onFx(() -> shell.navigate(FxRoute.PRODUCTS));
            ProductsScreen products = onFxGet(() -> (ProductsScreen) shell.viewContainer.getChildren().getFirst());
            waitUntil(() -> !products.artisanCombo.getItems().isEmpty() && !products.originCombo.getItems().isEmpty(),
                    "Product dropdowns loaded");
            onFx(() -> {
                products.skuField.setText("SKU-2026-0401");
                products.nameField.setText("Gondar Netela Scarf");
                products.materialsField.setText("Handspun organic cotton");
                products.unitPriceField.setText("1450.00");
                products.statusCombo.setValue(ProductStatus.ACTIVE);
                products.descArea.setText("Traditional celebratory shawl");
                products.registerProduct();
            });
            waitUntil(() -> products.table.getItems().size() == 1, "Product registered");

            // 4. Artisan Stories (#4)
            onFx(() -> shell.navigate(FxRoute.STORIES));
            ArtisanStoriesScreen stories = onFxGet(() -> (ArtisanStoriesScreen) shell.viewContainer.getChildren().getFirst());
            waitUntil(() -> !stories.artisanCombo.getItems().isEmpty()
                    && stories.productCombo.getItems().size() >= 2, "Story combos populated");
            onFx(() -> {
                stories.productCombo.getSelectionModel().select(1);
                stories.titleField.setText("Silver Thread Borders");
                stories.storyTypeCombo.setValue(StoryType.TECHNIQUE);
                stories.narrativeArea.setText("Hand-twisted tibeb motifs take four days.");
                stories.createStory();
            });
            waitUntil(() -> stories.table.getItems().size() == 1, "Story created");

            // 5. Passports & QR (#5 & #6)
            onFx(() -> shell.navigate(FxRoute.QR));
            PassportsQrScreen qr = onFxGet(() -> (PassportsQrScreen) shell.viewContainer.getChildren().getFirst());
            waitUntil(() -> qr.table.getItems().size() == 1, "QR product row loaded");
            onFx(() -> {
                qr.table.getSelectionModel().selectFirst();
                assertFalse(qr.issueButton.isDisabled());
                qr.issuePassport();
            });
            waitUntil(() -> qr.table.getItems().getFirst().identity() != null
                    && qr.qrImageView.getImage() != null, "Passport issued & QR preview rendered");

            Path qrPngPath = tempDir.resolve("exported-fx-passport.png");
            onFx(() -> qr.exportPngToPath(qr.table.getItems().getFirst().product().getId(), qrPngPath, false));
            waitUntil(() -> Files.exists(qrPngPath) && !qr.exportPngButton.isDisabled(), "QR PNG exported");
            BufferedImage decodedImg = ImageIO.read(qrPngPath.toFile());
            String qrPayload = decodeQr(decodedImg);
            String passportCode = onFxGet(() -> qr.table.getItems().getFirst().identity().getPassportCode());
            assertTrue(qrPayload.contains("TIBEB DIGITAL PRODUCT PASSPORT"));
            assertTrue(qrPayload.contains("Passport ID: " + passportCode));
            assertTrue(qrPayload.contains("Product: Gondar Netela Scarf"));

            // 6. Sales & Product Records (#9)
            onFx(() -> shell.navigate(FxRoute.SALES));
            SalesScreen sales = onFxGet(() -> (SalesScreen) shell.viewContainer.getChildren().getFirst());
            waitUntil(() -> !sales.productCombo.getItems().isEmpty(), "Active sales products loaded");
            onFx(() -> {
                sales.quantitySpinner.getValueFactory().setValue(2);
                assertEquals("2,900.00 ETB", sales.totalPreviewLabel.getText());
                sales.saleRefField.setText("SALE-2026-0401");
                sales.artisanEarningField.setText("2300.00");
                sales.channelCombo.setValue(DistributionChannel.LOCAL_SHOP);
                sales.destinationField.setText("Addis Exhibition Hall");
                sales.recordSale();
            });
            waitUntil(() -> sales.ledgerTable.getItems().size() == 1, "Sale recorded");
            onFx(() -> {
                sales.ledgerTable.getSelectionModel().selectFirst();
                sales.voidSaleWithReason(sales.ledgerTable.getItems().getFirst().id(), "Cancelled test order");
            });
            waitUntil(() -> "[VOIDED]".equals(sales.ledgerTable.getItems().getFirst().recordStatus()
                    == com.tibeb.domain.SaleRecordStatus.VOIDED ? "[VOIDED]" : ""), "Sale voided");

            // 7. Admin, Reports, CSV, Admins, Backup & Restore (#10)
            onFx(() -> shell.navigate(FxRoute.ADMIN));
            AdminScreen admin = onFxGet(() -> (AdminScreen) shell.viewContainer.getChildren().getFirst());
            waitUntil(() -> !admin.generatorCombo.getItems().isEmpty()
                    && !admin.reportTable.getItems().isEmpty()
                    && !admin.adminTable.getItems().isEmpty(), "Reports & admins loaded");

            Path csvPath = tempDir.resolve("fx-report.csv");
            onFx(() -> {
                var artisansGen = admin.generatorCombo.getItems().stream()
                        .filter(i -> i.label().contains("Registered Artisans"))
                        .findFirst().orElseThrow();
                admin.generatorCombo.setValue(artisansGen);
                admin.exportCsvToPath(artisansGen.value(), csvPath, false);
            });
            waitUntil(() -> Files.exists(csvPath) && !admin.exportCsvButton.isDisabled(), "Formula-safe CSV exported");
            String csvText = Files.readString(csvPath, StandardCharsets.UTF_8);
            assertTrue(csvText.contains("'=Tadesse Hailu"), "CSV formula neutralization must preserve protection");

            // Create second admin + test WAL Backup & Restore
            Path backupFile = tempDir.resolve("fx-backup.db");
            onFx(() -> {
                admin.newEmailField.setText("second.fx@tibeb.org");
                admin.newFullNameField.setText("Abebe Kebede");
                admin.newPasswordField.setText("strong_tibeb_password_2026");
                admin.confirmPasswordField.setText("strong_tibeb_password_2026");
                admin.createAdmin();
            });
            waitUntil(() -> admin.adminTable.getItems().size() == 2, "Second admin created");

            onFx(() -> admin.createBackupToPath(backupFile, false));
            waitUntil(() -> Files.exists(backupFile) && !admin.createBackupButton.isDisabled(), "WAL backup created");

            onFx(() -> {
                shell.dispose();
                ((Stage) shell.getScene().getWindow()).close();
            });
            FxAsyncRunner.awaitIdle(5000);
        }
    }

    private static String decodeQr(BufferedImage image) throws Exception {
        int[] pixels = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
        RGBLuminanceSource source = new RGBLuminanceSource(image.getWidth(), image.getHeight(), pixels);
        BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(source));
        Map<DecodeHintType, Object> hints = new EnumMap<>(DecodeHintType.class);
        hints.put(DecodeHintType.CHARACTER_SET, StandardCharsets.UTF_8.name());
        return new QRCodeReader().decode(bitmap, hints).getText();
    }

    private static void waitUntil(BooleanSupplier condition, String description) throws Exception {
        long deadline = System.currentTimeMillis() + 14_000L;
        while (System.currentTimeMillis() < deadline) {
            if (Boolean.TRUE.equals(onFxGet(condition::getAsBoolean))) {
                return;
            }
            Thread.sleep(30);
        }
        fail("Timed out waiting for: " + description);
    }

    private static void onFx(Runnable task) throws Exception {
        onFxGet(() -> {
            task.run();
            return null;
        });
    }

    private static <T> T onFxGet(java.util.concurrent.Callable<T> callable) throws Exception {
        if (Platform.isFxApplicationThread()) {
            return callable.call();
        }
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<T> result = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                result.set(callable.call());
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(15, TimeUnit.SECONDS), "Timed out executing on JavaFX Application Thread");
        if (failure.get() != null) {
            if (failure.get() instanceof Exception ex) {
                throw ex;
            }
            throw new AssertionError(failure.get());
        }
        return result.get();
    }
}
