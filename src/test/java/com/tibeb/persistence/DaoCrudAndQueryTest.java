package com.tibeb.persistence;

import com.tibeb.domain.Administrator;
import com.tibeb.domain.ArchivalStatus;
import com.tibeb.domain.Artisan;
import com.tibeb.domain.ArtisanReportRow;
import com.tibeb.domain.ArtisanStory;
import com.tibeb.domain.CatalogueFilter;
import com.tibeb.domain.CatalogueItemView;
import com.tibeb.domain.CategoryReportRow;
import com.tibeb.domain.CraftCategory;
import com.tibeb.domain.CraftOrigin;
import com.tibeb.domain.DigitalIdentity;
import com.tibeb.domain.DistributionChannel;
import com.tibeb.domain.IdentityStatus;
import com.tibeb.domain.MoneySantim;
import com.tibeb.domain.Product;
import com.tibeb.domain.ProductPassportView;
import com.tibeb.domain.ProductReportRow;
import com.tibeb.domain.ProductStatus;
import com.tibeb.domain.SaleLedgerView;
import com.tibeb.domain.SaleRecord;
import com.tibeb.domain.SaleRecordStatus;
import com.tibeb.domain.SalesAuditSummary;
import com.tibeb.domain.StoryType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DaoCrudAndQueryTest {

    @TempDir
    Path tempDir;

    private DatabaseManager db;
    private SqliteArtisanDao artisanDao;
    private SqliteCraftCategoryDao categoryDao;
    private SqliteCraftOriginDao originDao;
    private SqliteProductDao productDao;
    private SqliteArtisanStoryDao storyDao;
    private SqliteDigitalIdentityDao identityDao;
    private SqliteSaleRecordDao saleDao;
    private SqliteAdministratorDao adminDao;
    private SqliteCatalogueQueryDao catalogueDao;
    private SqlitePassportQueryDao passportDao;
    private SqliteReportQueryDao reportDao;

    @BeforeEach
    void setUp() {
        db = new DatabaseManager(tempDir);
        db.initialize();
        TransactionManager tx = new TransactionManager(db);
        artisanDao = new SqliteArtisanDao(tx);
        categoryDao = new SqliteCraftCategoryDao(tx);
        originDao = new SqliteCraftOriginDao(tx);
        productDao = new SqliteProductDao(tx);
        storyDao = new SqliteArtisanStoryDao(tx);
        identityDao = new SqliteDigitalIdentityDao(tx);
        saleDao = new SqliteSaleRecordDao(tx);
        adminDao = new SqliteAdministratorDao(tx);
        catalogueDao = new SqliteCatalogueQueryDao(tx);
        passportDao = new SqlitePassportQueryDao(tx);
        reportDao = new SqliteReportQueryDao(tx);
    }

    @AfterEach
    void tearDown() {
        if (db != null) {
            db.close();
        }
    }

    @Test
    void exercisesFullCrudCatalogueSearchPassportLookupAndVoidAwareReports() throws Exception {
        CraftCategory weaving = categoryDao.findByName("traditional weaving").orElseThrow();
        CraftOrigin gondar = originDao.insert(new CraftOrigin(
                null, "Gondar Highlands", "Amhara", weaving.getId(), weaving.getName(),
                "Traditional cotton spinning", "Pit loom", ArchivalStatus.ACTIVE, null, null));

        Artisan abebe = artisanDao.insert(new Artisan(
                null, "ART-100", "Abebe Bekele", "Amhara", "Gondar", "Weaving", 18,
                "Third-generation weaver", "0911000000", ArchivalStatus.ACTIVE, null, null));
        assertEquals(1, artisanDao.findPotentialDuplicates("  abebe bekele ", "amhara").size());

        Product gabi = productDao.insert(new Product(
                null, "SKU-GABI-1", "100% Cotton Gabi", abebe.getId(), gondar.getId(),
                "Hand-spun cotton", "Warm shawl", MoneySantim.parseEtb("2500.00"),
                ProductStatus.ACTIVE, null, null));

        storyDao.insert(new ArtisanStory(
                null, abebe.getId(), null, "Family Loom", StoryType.BACKGROUND,
                "Learned at age 12.", null, null));
        Thread.sleep(5);
        ArtisanStory prodStory = storyDao.insert(new ArtisanStory(
                null, abebe.getId(), gabi.getId(), "Three-Border Pattern", StoryType.HERITAGE,
                "Ceremonial Tibeb motif.", null, null));

        assertEquals(prodStory.getId(), storyDao.findLatestForProduct(gabi.getId()).orElseThrow().getId());

        identityDao.insert(new DigitalIdentity(
                null, gabi.getId(), "TIBEB-2026-000100", "TIBEB DIGITAL PRODUCT PASSPORT",
                "b".repeat(64), IdentityStatus.ACTIVE, Instant.now(), Instant.now()));

        // Catalogue LIKE escaping: '%' should match literal '%' in '100% Cotton Gabi' only
        List<CatalogueItemView> percentMatches = catalogueDao.search(
                new CatalogueFilter("%", null, null, null, null, null));
        assertEquals(1, percentMatches.size());
        assertEquals("TIBEB-2026-000100", percentMatches.getFirst().passportCode());

        // Passport lookup by passport_code and SKU
        ProductPassportView view = passportDao.findByPassportCode("tibeb-2026-000100").orElseThrow();
        assertEquals(gabi.getId(), view.product().getId());
        assertEquals(2, view.stories().size());
        assertEquals(prodStory.getId(), view.stories().getFirst().getId());
        assertTrue(passportDao.findByProductSku("SKU-GABI-1").isPresent());

        // Sales + Voiding + Audit Reporting
        Administrator admin = adminDao.insert(new Administrator(
                null, "verifier", "pbkdf2_sha256$600000$s$h", "Audit Admin",
                true, 0, null, null, null));
        adminDao.recordFailedLogin(admin.getId(), 5, Instant.now().plusSeconds(900));
        assertEquals(5, adminDao.findByUsername("VERIFIER").orElseThrow().getFailedLoginAttempts());
        adminDao.resetLoginFailures(admin.getId());
        assertNull(adminDao.findByUsername("verifier").orElseThrow().getLockedUntil());

        saleDao.insert(new SaleRecord(
                null, "SAL-101", gabi.getId(), 2, MoneySantim.parseEtb("2500.00"), null,
                MoneySantim.parseEtb("4400.00"), DistributionChannel.TOURIST, "Gondar Shop",
                LocalDate.of(2026, 12, 3), "Recorded sale", null, "", null, null, null));
        SaleRecord toVoid = saleDao.insert(new SaleRecord(
                null, "SAL-102", gabi.getId(), 1, MoneySantim.parseEtb("2500.00"), null,
                MoneySantim.parseEtb("2000.00"), DistributionChannel.EXPORTER, "Berlin",
                LocalDate.of(2026, 12, 3), "Mistake", null, "", null, null, null));
        saleDao.voidSale(toVoid.getId(), "Duplicate entry", Instant.now(), admin.getId());

        List<SaleLedgerView> allLedger = saleDao.findLedgerViews(null);
        assertEquals(2, allLedger.size());
        List<SaleLedgerView> voidedOnly = saleDao.findLedgerViews(SaleRecordStatus.VOIDED);
        assertEquals(1, voidedOnly.size());
        assertEquals("verifier", voidedOnly.getFirst().voidedByUsername());
        assertNotNull(voidedOnly.getFirst().voidedAt());

        SalesAuditSummary summary = reportDao.fetchSalesAuditSummary();
        assertEquals(1L, summary.recordedCount());
        assertEquals(2L, summary.recordedUnits());
        assertEquals(500_000L, summary.recordedTotalAmount().getSantim());
        assertEquals(440_000L, summary.recordedArtisanEarnings().getSantim());
        assertEquals(1L, summary.voidedCount());
        assertEquals(1L, summary.voidedUnits());
        assertEquals(250_000L, summary.voidedTotalAmount().getSantim());

        List<ArtisanReportRow> artisanReport = reportDao.fetchArtisanReport();
        assertEquals(1, artisanReport.size());
        assertEquals(440_000L, artisanReport.getFirst().recordedArtisanEarnings().getSantim());

        List<ProductReportRow> productReport = reportDao.fetchProductReport();
        assertEquals(1, productReport.size());
        assertEquals(1L, productReport.getFirst().voidedCount());

        List<CategoryReportRow> categoryReport = reportDao.fetchCategoryReport();
        assertEquals(9, categoryReport.size());
    }

    @Test
    void originFindByStatusAndFindActiveSelectableHandleMixedArchivalCorrectly() {
        CraftCategory activeCat = categoryDao.findByName("Pottery").orElseThrow();
        CraftCategory archivedCat = categoryDao.insert(new CraftCategory(
                null, "Temp Category", "To archive", false, ArchivalStatus.ACTIVE, null, null));

        CraftOrigin archivedOriginActiveCat = originDao.insert(new CraftOrigin(
                null, "Kechene", "Addis Ababa", activeCat.getId(), activeCat.getName(),
                "Clay pottery", "Wheel", ArchivalStatus.ACTIVE, null, null));
        originDao.updateStatus(archivedOriginActiveCat.getId(), ArchivalStatus.ARCHIVED);

        CraftOrigin activeOriginArchivedCat = originDao.insert(new CraftOrigin(
                null, "Bale", "Oromia", archivedCat.getId(), archivedCat.getName(),
                "Heritage", "Handcraft", ArchivalStatus.ACTIVE, null, null));
        categoryDao.updateStatus(archivedCat.getId(), ArchivalStatus.ARCHIVED);

        CraftOrigin selectableOrigin = originDao.insert(new CraftOrigin(
                null, "Jimma", "Oromia", activeCat.getId(), activeCat.getName(),
                "Active clay", "Handcraft", ArchivalStatus.ACTIVE, null, null));

        // findByStatus(ARCHIVED) must still return archivedOriginActiveCat even though its category is ACTIVE
        List<CraftOrigin> archived = originDao.findByStatus(ArchivalStatus.ARCHIVED);
        assertEquals(1, archived.size());
        assertEquals(archivedOriginActiveCat.getId(), archived.getFirst().getId());

        // findByStatus(ACTIVE) returns both ACTIVE origins regardless of category status
        List<CraftOrigin> active = originDao.findByStatus(ArchivalStatus.ACTIVE);
        assertEquals(2, active.size());

        // findActiveSelectable() returns ONLY active origin under active category
        List<CraftOrigin> selectable = originDao.findActiveSelectable();
        assertEquals(1, selectable.size());
        assertEquals(selectableOrigin.getId(), selectable.getFirst().getId());
        assertTrue(selectable.stream().noneMatch(o -> o.getId().equals(activeOriginArchivedCat.getId())));
    }
}
