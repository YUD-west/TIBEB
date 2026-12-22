package com.tibeb.service;

import com.tibeb.domain.ArchivalStatus;
import com.tibeb.domain.Artisan;
import com.tibeb.domain.ArtisanStory;
import com.tibeb.domain.AuthorizationException;
import com.tibeb.domain.CraftCategory;
import com.tibeb.domain.CraftOrigin;
import com.tibeb.domain.DistributionChannel;
import com.tibeb.domain.DuplicateOrConflictException;
import com.tibeb.domain.MoneySantim;
import com.tibeb.domain.PersistenceException;
import com.tibeb.domain.Product;
import com.tibeb.domain.ProductStatus;
import com.tibeb.domain.SaleRecord;
import com.tibeb.domain.SaleRecordStatus;
import com.tibeb.domain.SalesAuditSummary;
import com.tibeb.domain.StoryType;
import com.tibeb.domain.ValidationException;
import com.tibeb.persistence.AdministratorDao;
import com.tibeb.persistence.ArtisanDao;
import com.tibeb.persistence.ArtisanStoryDao;
import com.tibeb.persistence.BackupManager;
import com.tibeb.persistence.CraftCategoryDao;
import com.tibeb.persistence.CraftOriginDao;
import com.tibeb.persistence.DatabaseManager;
import com.tibeb.persistence.ProductDao;
import com.tibeb.persistence.ReportQueryDao;
import com.tibeb.persistence.SaleRecordDao;
import com.tibeb.persistence.SqliteAdministratorDao;
import com.tibeb.persistence.SqliteArtisanDao;
import com.tibeb.persistence.SqliteArtisanStoryDao;
import com.tibeb.persistence.SqliteCraftCategoryDao;
import com.tibeb.persistence.SqliteCraftOriginDao;
import com.tibeb.persistence.SqliteProductDao;
import com.tibeb.persistence.SqliteReportQueryDao;
import com.tibeb.persistence.SqliteSaleRecordDao;
import com.tibeb.persistence.TransactionManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class RegistrySalesAndReportServiceTest {

    @TempDir
    Path tempDir;

    private record Env(
            DatabaseManager db,
            TransactionManager tx,
            AdministratorDao adminDao,
            ArtisanDao artisanDao,
            CraftCategoryDao categoryDao,
            CraftOriginDao originDao,
            ProductDao productDao,
            ArtisanStoryDao storyDao,
            SaleRecordDao saleRecordDao,
            ReportQueryDao reportQueryDao,
            BackupManager backupManager,
            AuthService authService,
            ArtisanService artisanService,
            CraftCategoryService categoryService,
            CraftOriginService originService,
            ProductService productService,
            ArtisanStoryService storyService,
            SalesService salesService,
            ReportService reportService,
            BackupService backupService
    ) implements AutoCloseable {
        @Override
        public void close() {
            db.close();
        }
    }

    private Env openAuthenticatedEnv(String name) {
        DatabaseManager db = new DatabaseManager(tempDir.resolve(name));
        db.initialize();
        TransactionManager tx = new TransactionManager(db);
        AdministratorDao adminDao = new SqliteAdministratorDao(tx);
        ArtisanDao artisanDao = new SqliteArtisanDao(tx);
        CraftCategoryDao categoryDao = new SqliteCraftCategoryDao(tx);
        CraftOriginDao originDao = new SqliteCraftOriginDao(tx);
        ProductDao productDao = new SqliteProductDao(tx);
        ArtisanStoryDao storyDao = new SqliteArtisanStoryDao(tx);
        SaleRecordDao saleRecordDao = new SqliteSaleRecordDao(tx);
        ReportQueryDao reportQueryDao = new SqliteReportQueryDao(tx);
        BackupManager backupManager = new BackupManager(db);

        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-04T10:00:00Z"), ZoneId.of("Africa/Addis_Ababa"));
        AuthService auth = new AuthService(adminDao, fixedClock);
        auth.createFirstAdministrator("masteradmin", "Master Admin", "tibeb_admin_pass_2026".toCharArray());
        auth.login("masteradmin", "tibeb_admin_pass_2026".toCharArray());

        ArtisanService artisanService = new ArtisanService(artisanDao, auth, fixedClock);
        CraftCategoryService categoryService = new CraftCategoryService(categoryDao, auth);
        CraftOriginService originService = new CraftOriginService(originDao, categoryDao, auth);
        ProductService productService = new ProductService(productDao, artisanDao, originDao, categoryDao, auth, fixedClock);
        ArtisanStoryService storyService = new ArtisanStoryService(storyDao, artisanDao, productDao, auth);
        SalesService salesService = new SalesService(saleRecordDao, productDao, auth, fixedClock);
        ReportService reportService = new ReportService(reportQueryDao, saleRecordDao, auth);
        BackupService backupService = new BackupService(backupManager, auth);

        return new Env(db, tx, adminDao, artisanDao, categoryDao, originDao, productDao, storyDao,
                saleRecordDao, reportQueryDao, backupManager, auth, artisanService, categoryService,
                originService, productService, storyService, salesService, reportService, backupService);
    }

    @Test
    void registryCrudPositiveIdsOptionASalesLockAndOriginEditsWorkCorrectly() {
        try (Env env = openAuthenticatedEnv("registry-crud-and-option-a")) {
            // Positive & null ID validation across services
            assertThrows(ValidationException.class, () -> env.artisanService().findById(0L));
            assertThrows(ValidationException.class, () -> env.artisanService().archiveArtisan(-1L));
            assertThrows(ValidationException.class, () -> env.productService().findById(-5L));
            assertThrows(ValidationException.class, () -> env.productService().updateProductStatus(0L, ProductStatus.UNAVAILABLE));
            assertThrows(ValidationException.class, () -> env.storyService().deleteStory(0L));
            assertThrows(ValidationException.class, () -> env.storyService().findByArtisanId(-2L));
            assertThrows(ValidationException.class, () -> env.originService().archiveOrigin(0L));
            assertThrows(ValidationException.class, () -> env.categoryService().archiveCategory(0L));
            assertThrows(ValidationException.class, () -> env.salesService().voidSale(0L, "Invalid ID"));

            // Artisan CRUD: register, findById, findByStatus, updateArtisan, archive/reactivate, duplicate hint, delete
            Artisan a1 = env.artisanService().registerArtisan(new Artisan(
                    null, "art-2026-0001", "Bekele Gemechu", "Oromia", "Bishoftu",
                    "Wood Carving", 12, "Bio", "Tel-1", ArchivalStatus.ACTIVE, null, null));
            Artisan a2 = env.artisanService().registerArtisan(new Artisan(
                    null, "", "Abebech Tadesse", "Oromia", "Bishoftu",
                    "Wood Carving", 10, "Bio", "Tel-2", ArchivalStatus.ACTIVE, null, null));
            assertEquals("ART-2026-0002", a2.getArtisanCode());
            assertEquals("Bekele Gemechu", env.artisanService().findById(a1.getId()).orElseThrow().getFullName());
            assertFalse(env.artisanService().findPotentialDuplicates("Bekele Gemechu", "Oromia").isEmpty());

            a2.setCraftSpecialty("Fine Wood & Horn Carving");
            Artisan updatedA2 = env.artisanService().updateArtisan(a2);
            assertEquals("Fine Wood & Horn Carving", updatedA2.getCraftSpecialty());
            env.artisanService().archiveArtisan(a2.getId());
            assertEquals(1, env.artisanService().findByStatus(ArchivalStatus.ARCHIVED).size());
            env.artisanService().reactivateArtisan(a2.getId());
            assertEquals(2, env.artisanService().findByStatus(ArchivalStatus.ACTIVE).size());

            Artisan tempArtisan = env.artisanService().registerArtisan(new Artisan(
                    null, "", "Temp Artisan", "Amhara", "", "Pottery", 3, "", "",
                    ArchivalStatus.ACTIVE, null, null));
            env.artisanService().deleteArtisan(tempArtisan.getId());
            assertTrue(env.artisanService().findById(tempArtisan.getId()).isEmpty());

            // Category CRUD: add, duplicate, rename, findByStatus, archive, reactivate
            CraftCategory pottery = env.categoryDao().findByName("Pottery").orElseThrow();
            CraftCategory createdCat = env.categoryService().addCategory("Horn Craft", "Carved horn vessels");
            assertThrows(DuplicateOrConflictException.class,
                    () -> env.categoryService().addCategory("horn craft", "Case duplicate"));
            assertThrows(DuplicateOrConflictException.class,
                    () -> env.categoryService().renameCategory(createdCat.getId(), "POTTERY", "Collide rename"));
            CraftCategory renamedCat = env.categoryService().renameCategory(
                    createdCat.getId(), "Ethiopian Horn Craft", "Updated description");
            assertEquals("Ethiopian Horn Craft", renamedCat.getName());

            // CraftOrigin CRUD + duplicate tuple + editing existing ACTIVE origin when parent category archived
            CraftOrigin origin = env.originService().createOrigin(new CraftOrigin(
                    null, "Bishoftu Horn Guild", "Oromia", renamedCat.getId(), "",
                    "Cultural background", "Hand carving", ArchivalStatus.ACTIVE, null, null));
            assertThrows(DuplicateOrConflictException.class, () -> env.originService().createOrigin(new CraftOrigin(
                    null, "bishoftu horn guild", "OROMIA", renamedCat.getId(), "", "Culture", "",
                    ArchivalStatus.ACTIVE, null, null)));
            assertTrue(env.originService().findActiveSelectable().stream()
                    .anyMatch(o -> o.getId().equals(origin.getId())));

            // Archive parent category:
            // (a) unrelated edit to already-ACTIVE origin MUST still succeed!
            env.categoryService().archiveCategory(renamedCat.getId());
            assertFalse(env.categoryService().findByStatus(ArchivalStatus.ARCHIVED).isEmpty());
            origin.setCulturalBackground("Updated while parent category archived.");
            CraftOrigin editedWhileCatArchived = env.originService().updateOrigin(origin);
            assertEquals("Updated while parent category archived.", editedWhileCatArchived.getCulturalBackground());

            // (b) switching another origin into archived category, creating under archived category, or reactivating ARCHIVED->ACTIVE are blocked
            CraftOrigin potteryOrigin = env.originService().createOrigin(new CraftOrigin(
                    null, "Temp Origin", "Tigray", pottery.getId(), "", "Culture", "",
                    ArchivalStatus.ACTIVE, null, null));
            potteryOrigin.setCraftCategoryId(renamedCat.getId());
            assertThrows(DuplicateOrConflictException.class, () -> env.originService().updateOrigin(potteryOrigin));
            assertThrows(DuplicateOrConflictException.class, () -> env.originService().createOrigin(new CraftOrigin(
                    null, "Blocked Guild", "Oromia", renamedCat.getId(), "", "Culture", "",
                    ArchivalStatus.ACTIVE, null, null)));
            env.originService().archiveOrigin(origin.getId());
            assertThrows(DuplicateOrConflictException.class, () -> env.originService().reactivateOrigin(origin.getId()));
            env.originService().deleteOrigin(potteryOrigin.getId());

            // Product registration blocked under archived category/origin/artisan
            assertThrows(DuplicateOrConflictException.class, () -> env.productService().registerProduct(new Product(
                    null, "", "Blocked Under Archived Origin", a1.getId(), origin.getId(),
                    "Horn", "", MoneySantim.parseEtb("200.00"), ProductStatus.ACTIVE, null, null)));
            env.categoryService().reactivateCategory(renamedCat.getId());
            env.originService().reactivateOrigin(origin.getId());

            env.artisanService().archiveArtisan(a2.getId());
            assertThrows(DuplicateOrConflictException.class, () -> env.productService().registerProduct(new Product(
                    null, "", "Blocked Under Archived Artisan", a2.getId(), origin.getId(),
                    "Horn", "", MoneySantim.parseEtb("200.00"), ProductStatus.ACTIVE, null, null)));
            env.artisanService().reactivateArtisan(a2.getId());

            // Product CRUD + Story CRUD + Option A (unlocked on story delete, permanently locked after RECORDED and VOIDED sales)
            assertEquals("SKU-2026-0001", env.productService().suggestNextProductSku());
            Product product = env.productService().registerProduct(new Product(
                    null, "", "Carved Ceremonial Cup", a1.getId(), origin.getId(),
                    "Natural horn", "Hand-polished cup", MoneySantim.parseEtb("450.00"),
                    ProductStatus.ACTIVE, null, null));
            assertEquals("SKU-2026-0001", product.getProductSku());
            assertEquals(1, env.productService().findByArtisanId(a1.getId()).size());
            assertTrue(env.productService().findById(product.getId()).isPresent());

            // Story CRUD: create, update (including mismatch check), findByArtisanId, findByProductId, delete
            assertThrows(ValidationException.class, () -> env.storyService().createStory(new ArtisanStory(
                    null, a2.getId(), product.getId(), "Mismatch Story",
                    StoryType.BACKGROUND, "Wrong owner.", null, null)));
            ArtisanStory s1 = env.storyService().createStory(new ArtisanStory(
                    null, a1.getId(), product.getId(), "Craft Story", StoryType.TECHNIQUE, "First", null, null));
            s1.setNarrative("Updated technique details.");
            ArtisanStory updatedS1 = env.storyService().updateStory(s1);
            assertEquals("Updated technique details.", updatedS1.getNarrative());
            updatedS1.setArtisanId(a2.getId());
            assertThrows(ValidationException.class, () -> env.storyService().updateStory(updatedS1));
            assertEquals(1, env.storyService().findByArtisanId(a1.getId()).size());
            assertEquals(1, env.storyService().findByProductId(product.getId()).size());

            // Option A locks artisan_id while story exists, unlocks when pre-sale story deleted
            product.setArtisanId(a2.getId());
            assertThrows(DuplicateOrConflictException.class, () -> env.productService().updateProduct(product));
            env.storyService().deleteStory(s1.getId());
            Product reassigned = env.productService().updateProduct(product);
            assertEquals(a2.getId(), reassigned.getArtisanId());

            // Null-ID validation on updateProduct / updateStory / updateArtisan / updateOrigin
            Product missingIdProd = new Product(null, "SKU-X", "No ID", a1.getId(), origin.getId(),
                    "Horn", "", MoneySantim.parseEtb("100.00"), ProductStatus.ACTIVE, null, null);
            assertThrows(ValidationException.class, () -> env.productService().updateProduct(missingIdProd));

            // Record sale -> voids it -> BOTH recorded sale AND voided sale enforce Option A permanently!
            SaleRecord sale = env.salesService().recordSale(new SaleRecord(
                    null, "", reassigned.getId(), 1, MoneySantim.parseEtb("450.00"), null,
                    MoneySantim.parseEtb("300.00"), DistributionChannel.TOURIST, "Addis",
                    LocalDate.of(2026, 12, 4), "", SaleRecordStatus.RECORDED, "", null, null, null));
            reassigned.setArtisanId(a1.getId());
            assertThrows(DuplicateOrConflictException.class, () -> env.productService().updateProduct(reassigned));

            env.salesService().voidSale(sale.getId(), "Verify Option A remains locked even after voiding");
            assertThrows(DuplicateOrConflictException.class, () -> env.productService().updateProduct(reassigned));

            // Deleting artisan/product blocked by ON DELETE RESTRICT
            assertThrows(DuplicateOrConflictException.class, () -> env.productService().deleteProduct(reassigned.getId()));
            assertThrows(DuplicateOrConflictException.class, () -> env.artisanService().deleteArtisan(a2.getId()));

            // Unrelated edits + updateProductStatus on product with archived refs succeed
            reassigned.setArtisanId(a2.getId()); // restore unchanged owner
            env.artisanService().archiveArtisan(a2.getId());
            env.originService().archiveOrigin(origin.getId());
            env.categoryService().archiveCategory(renamedCat.getId());
            reassigned.setName("Ceremonial Horn Chalice");
            Product unrelatedUpdate = env.productService().updateProduct(reassigned);
            assertEquals("Ceremonial Horn Chalice", unrelatedUpdate.getName());
            Product statusUpdated = env.productService().updateProductStatus(reassigned.getId(), ProductStatus.UNAVAILABLE);
            assertEquals(ProductStatus.UNAVAILABLE, statusUpdated.getStatus());

            // Unreferenced product can be deleted cleanly
            env.categoryService().reactivateCategory(renamedCat.getId());
            env.originService().reactivateOrigin(origin.getId());
            env.artisanService().reactivateArtisan(a2.getId());
            Product deletable = env.productService().registerProduct(new Product(
                    null, "", "Deletable Draft", a2.getId(), origin.getId(),
                    "Horn", "", MoneySantim.parseEtb("100.00"), ProductStatus.ACTIVE, null, null));
            env.productService().deleteProduct(deletable.getId());
            assertTrue(env.productService().findById(deletable.getId()).isEmpty());
        }
    }

    @Test
    void sqliteBackedCollisionAdvancementExhaustionAndNonCodeConflictRejection() {
        try (Env env = openAuthenticatedEnv("sqlite-collisions")) {
            CraftCategory weaving = env.categoryDao().findByName("Traditional Weaving").orElseThrow();
            CraftOrigin origin = env.originService().createOrigin(new CraftOrigin(
                    null, "Lal Guild", "Amhara", weaving.getId(), "", "Heritage", "Weaving",
                    ArchivalStatus.ACTIVE, null, null));

            // 1. ArtisanService SQLite-backed concurrent collision advancement + exhaustion
            AtomicInteger injectArtisanCollisions = new AtomicInteger(2);
            ArtisanDao collidingArtisanDao = new SqliteArtisanDao(env.tx()) {
                @Override
                public Artisan insert(Artisan artisan) {
                    if (injectArtisanCollisions.getAndDecrement() > 0) {
                        Artisan rival = new Artisan(null, artisan.getArtisanCode().toLowerCase(),
                                "Rival Artisan " + artisan.getArtisanCode(), "Amhara", "", "Weaving",
                                5, "", "", ArchivalStatus.ACTIVE, null, null);
                        super.insert(rival);
                    }
                    return super.insert(artisan);
                }
            };
            ArtisanService racingArtisanService = new ArtisanService(
                    collidingArtisanDao, env.authService(), Clock.fixed(Instant.parse("2026-12-04T10:00:00Z"), ZoneId.of("Africa/Addis_Ababa")));

            Artisan winner = racingArtisanService.registerArtisan(new Artisan(
                    null, "", "Winner Artisan", "Amhara", "", "Weaving", 8, "", "",
                    ArchivalStatus.ACTIVE, null, null));
            assertEquals("ART-2026-0003", winner.getArtisanCode());

            injectArtisanCollisions.set(CodeGenerationSupport.MAX_COLLISION_RETRIES + 2);
            assertThrows(DuplicateOrConflictException.class, () -> racingArtisanService.registerArtisan(new Artisan(
                    null, "", "Exhausted Artisan", "Amhara", "", "Weaving", 8, "", "",
                    ArchivalStatus.ACTIVE, null, null)));

            // 2. ProductService SQLite-backed collision advancement, exhaustion & duplicate SKU rejection
            AtomicInteger injectSkuCollisions = new AtomicInteger(2);
            ProductDao collidingProductDao = new SqliteProductDao(env.tx()) {
                @Override
                public Product insert(Product product) {
                    if (injectSkuCollisions.getAndDecrement() > 0) {
                        super.insert(new Product(null, product.getProductSku().toLowerCase(), "Rival Prod",
                                winner.getId(), origin.getId(), "Cotton", "", MoneySantim.parseEtb("100.00"),
                                ProductStatus.ACTIVE, null, null));
                    }
                    return super.insert(product);
                }
            };
            ProductService racingProductService = new ProductService(
                    collidingProductDao, env.artisanDao(), env.originDao(), env.categoryDao(), env.authService(),
                    Clock.fixed(Instant.parse("2026-12-04T10:00:00Z"), ZoneId.of("Africa/Addis_Ababa")));

            assertEquals("SKU-2026-0001", racingProductService.suggestNextProductSku());
            Product wonProd = racingProductService.registerProduct(new Product(
                    null, "", "Winner Cloth", winner.getId(), origin.getId(), "Cotton", "",
                    MoneySantim.parseEtb("250.00"), ProductStatus.ACTIVE, null, null));
            assertEquals("SKU-2026-0003", wonProd.getProductSku());
            assertThrows(DuplicateOrConflictException.class, () -> racingProductService.registerProduct(new Product(
                    null, "sku-2026-0003", "User Dup SKU", winner.getId(), origin.getId(), "Cotton", "",
                    MoneySantim.parseEtb("250.00"), ProductStatus.ACTIVE, null, null)));

            injectSkuCollisions.set(CodeGenerationSupport.MAX_COLLISION_RETRIES + 2);
            assertThrows(DuplicateOrConflictException.class, () -> racingProductService.registerProduct(new Product(
                    null, "", "Exhausted SKU", winner.getId(), origin.getId(), "Cotton", "",
                    MoneySantim.parseEtb("250.00"), ProductStatus.ACTIVE, null, null)));

            // 3. SalesService SQLite-backed collision advancement, exhaustion & NON-RETRY on SQLite trigger conflict
            AtomicInteger injectSaleCollisions = new AtomicInteger(2);
            AtomicInteger triggerAttempts = new AtomicInteger(0);
            SaleRecordDao collidingSaleDao = new SqliteSaleRecordDao(env.tx()) {
                @Override
                public SaleRecord insert(SaleRecord sale) {
                    triggerAttempts.incrementAndGet();
                    if (injectSaleCollisions.getAndDecrement() > 0) {
                        super.insert(new SaleRecord(null, sale.getSaleReference().toLowerCase(), wonProd.getId(),
                                1, MoneySantim.parseEtb("250.00"), null, MoneySantim.parseEtb("200.00"),
                                DistributionChannel.TOURIST, "", LocalDate.of(2026, 12, 4), "",
                                SaleRecordStatus.RECORDED, "", null, null, null));
                    }
                    return super.insert(sale);
                }
            };
            SalesService racingSalesService = new SalesService(
                    collidingSaleDao, env.productDao(), env.authService(),
                    Clock.fixed(Instant.parse("2026-12-04T10:00:00Z"), ZoneId.of("Africa/Addis_Ababa")));

            assertEquals("SAL-2026-0001", racingSalesService.suggestNextSaleReference());
            SaleRecord wonSale = racingSalesService.recordSale(new SaleRecord(
                    null, "", wonProd.getId(), 1, MoneySantim.parseEtb("250.00"), null,
                    MoneySantim.parseEtb("200.00"), DistributionChannel.TOURIST, "", LocalDate.of(2026, 12, 4), "",
                    SaleRecordStatus.RECORDED, "", null, null, null));
            assertEquals("SAL-2026-0003", wonSale.getSaleReference());
            assertThrows(DuplicateOrConflictException.class, () -> racingSalesService.recordSale(new SaleRecord(
                    null, "sal-2026-0003", wonProd.getId(), 1, MoneySantim.parseEtb("250.00"), null,
                    MoneySantim.parseEtb("200.00"), DistributionChannel.TOURIST, "", LocalDate.of(2026, 12, 4), "",
                    SaleRecordStatus.RECORDED, "", null, null, null)));

            injectSaleCollisions.set(CodeGenerationSupport.MAX_COLLISION_RETRIES + 2);
            assertThrows(DuplicateOrConflictException.class, () -> racingSalesService.recordSale(new SaleRecord(
                    null, "", wonProd.getId(), 1, MoneySantim.parseEtb("250.00"), null,
                    MoneySantim.parseEtb("200.00"), DistributionChannel.TOURIST, "", LocalDate.of(2026, 12, 4), "",
                    SaleRecordStatus.RECORDED, "", null, null, null)));

            // Non-code SQLite trigger conflict MUST abort in 1 attempt with zero retries
            injectSaleCollisions.set(0);
            Product inactiveProd = env.productDao().insert(new Product(
                    null, "SKU-2026-9999", "Archived Product", winner.getId(), origin.getId(), "Cotton", "",
                    MoneySantim.parseEtb("100.00"), ProductStatus.ARCHIVED, null, null));
            ProductDao staleViewDao = new SqliteProductDao(env.tx()) {
                @Override
                public Optional<Product> findById(Long id) {
                    return super.findById(id).map(p -> {
                        p.setStatus(ProductStatus.ACTIVE);
                        return p;
                    });
                }
            };
            triggerAttempts.set(0);
            SalesService triggerTestSalesService = new SalesService(
                    collidingSaleDao, staleViewDao, env.authService(),
                    Clock.fixed(Instant.parse("2026-12-04T10:00:00Z"), ZoneId.of("Africa/Addis_Ababa")));
            assertThrows(DuplicateOrConflictException.class, () -> triggerTestSalesService.recordSale(new SaleRecord(
                    null, "", inactiveProd.getId(), 1, MoneySantim.parseEtb("100.00"), null,
                    MoneySantim.parseEtb("50.00"), DistributionChannel.TOURIST, "", LocalDate.of(2026, 12, 4), "",
                    SaleRecordStatus.RECORDED, "", null, null, null)));
            assertEquals(1, triggerAttempts.get(), "SQLite trigger failure must NOT retry auto-code generation");
        }
    }

    @Test
    void salesUsesSystemLocalDateInEthiopiaEatTimezoneAndEnforcesSantimBounds() {
        try (Env env = openAuthenticatedEnv("eat-timezone-sales")) {
            CraftCategory weaving = env.categoryDao().findByName("Traditional Weaving").orElseThrow();
            CraftOrigin origin = env.originService().createOrigin(new CraftOrigin(
                    null, "Eat Guild", "Addis Ababa", weaving.getId(), "", "Heritage", "Weaving",
                    ArchivalStatus.ACTIVE, null, null));
            Artisan artisan = env.artisanService().registerArtisan(new Artisan(
                    null, "", "Abebe", "Addis Ababa", "", "Weaving", 5, "", "", ArchivalStatus.ACTIVE, null, null));
            Product activeProduct = env.productService().registerProduct(new Product(
                    null, "", "EAT Cloth", artisan.getId(), origin.getId(), "Cotton", "",
                    MoneySantim.parseEtb("100.00"), ProductStatus.ACTIVE, null, null));
            Product unavailableProduct = env.productService().registerProduct(new Product(
                    null, "", "Unavailable Cloth", artisan.getId(), origin.getId(), "Cotton", "",
                    MoneySantim.parseEtb("100.00"), ProductStatus.UNAVAILABLE, null, null));
            Product archivedProduct = env.productService().registerProduct(new Product(
                    null, "", "Archived Cloth", artisan.getId(), origin.getId(), "Cotton", "",
                    MoneySantim.parseEtb("100.00"), ProductStatus.ARCHIVED, null, null));

            // Instant = 2026-12-03T22:30:00Z -> 2026-12-03 UTC, but 2026-12-04 01:30 EAT in Africa/Addis_Ababa!
            Clock eatMidnightClock = Clock.fixed(Instant.parse("2026-12-03T22:30:00Z"), ZoneId.of("Africa/Addis_Ababa"));
            SalesService eatSales = new SalesService(env.saleRecordDao(), env.productDao(), env.authService(), eatMidnightClock);

            SaleRecord acceptedEatToday = eatSales.recordSale(new SaleRecord(
                    null, "", activeProduct.getId(), 1, MoneySantim.parseEtb("100.00"), null,
                    MoneySantim.parseEtb("100.00"), DistributionChannel.TOURIST, "",
                    LocalDate.of(2026, 12, 4), "", SaleRecordStatus.RECORDED, "", null, null, null));
            assertEquals(LocalDate.of(2026, 12, 4), acceptedEatToday.getSaleDate());
            assertEquals(ProductStatus.ACTIVE, env.productDao().findById(activeProduct.getId()).orElseThrow().getStatus());

            assertThrows(ValidationException.class, () -> eatSales.recordSale(new SaleRecord(
                    null, "", activeProduct.getId(), 1, MoneySantim.parseEtb("100.00"), null,
                    MoneySantim.ZERO, DistributionChannel.TOURIST, "",
                    LocalDate.of(2026, 12, 5), "", SaleRecordStatus.RECORDED, "", null, null, null)));

            // UNAVAILABLE & ARCHIVED product sales rejected
            assertThrows(DuplicateOrConflictException.class, () -> eatSales.recordSale(new SaleRecord(
                    null, "", unavailableProduct.getId(), 1, MoneySantim.parseEtb("100.00"), null,
                    MoneySantim.ZERO, DistributionChannel.TOURIST, "",
                    LocalDate.of(2026, 12, 4), "", SaleRecordStatus.RECORDED, "", null, null, null)));
            assertThrows(DuplicateOrConflictException.class, () -> eatSales.recordSale(new SaleRecord(
                    null, "", archivedProduct.getId(), 1, MoneySantim.parseEtb("100.00"), null,
                    MoneySantim.ZERO, DistributionChannel.TOURIST, "",
                    LocalDate.of(2026, 12, 4), "", SaleRecordStatus.RECORDED, "", null, null, null)));

            // artisanEarning > totalAmount, quantity bounds, and unitPrice bounds tested directly through recordSale()
            assertThrows(ValidationException.class, () -> eatSales.recordSale(new SaleRecord(
                    null, "", activeProduct.getId(), 2, MoneySantim.parseEtb("100.00"), null,
                    MoneySantim.parseEtb("250.00"), DistributionChannel.TOURIST, "",
                    LocalDate.of(2026, 12, 4), "", SaleRecordStatus.RECORDED, "", null, null, null)));
            assertThrows(ValidationException.class, () -> eatSales.recordSale(new SaleRecord(
                    null, "", activeProduct.getId(), 0, MoneySantim.parseEtb("100.00"), MoneySantim.ZERO,
                    MoneySantim.ZERO, DistributionChannel.TOURIST, "",
                    LocalDate.of(2026, 12, 4), "", SaleRecordStatus.RECORDED, "", null, null, null)));
            assertThrows(ValidationException.class, () -> eatSales.recordSale(new SaleRecord(
                    null, "", activeProduct.getId(), MoneySantim.MAX_SALE_QUANTITY + 1,
                    MoneySantim.parseEtb("10.00"), MoneySantim.ZERO, MoneySantim.ZERO,
                    DistributionChannel.TOURIST, "", LocalDate.of(2026, 12, 4), "",
                    SaleRecordStatus.RECORDED, "", null, null, null)));
            assertThrows(ValidationException.class, () -> eatSales.recordSale(new SaleRecord(
                    null, "", activeProduct.getId(), 1,
                    MoneySantim.ofSantim(MoneySantim.MAX_UNIT_PRICE_SANTIM + 1L), null, MoneySantim.ZERO,
                    DistributionChannel.TOURIST, "", LocalDate.of(2026, 12, 4), "",
                    SaleRecordStatus.RECORDED, "", null, null, null)));
            assertThrows(ValidationException.class, () -> eatSales.recordSale(new SaleRecord(
                    null, "", activeProduct.getId(), 1,
                    MoneySantim.ofSantim(-1L), null, MoneySantim.ZERO,
                    DistributionChannel.TOURIST, "", LocalDate.of(2026, 12, 4), "",
                    SaleRecordStatus.RECORDED, "", null, null, null)));

            // Max santim boundaries: 1,000,000 * 10,000,000,000 santim fits cleanly in 64-bit long
            SaleRecord maxSale = eatSales.recordSale(new SaleRecord(
                    null, "", activeProduct.getId(),
                    MoneySantim.MAX_SALE_QUANTITY,
                    MoneySantim.ofBoundedUnitPriceSantim(MoneySantim.MAX_UNIT_PRICE_SANTIM),
                    null,
                    MoneySantim.ZERO,
                    DistributionChannel.EXPORTER, "Export", LocalDate.of(2026, 12, 4), "",
                    SaleRecordStatus.RECORDED, "", null, null, null));
            assertEquals(10_000_000_000_000_000L, maxSale.getTotalAmount().getSantim());
            assertEquals(ProductStatus.ACTIVE, env.productDao().findById(activeProduct.getId()).orElseThrow().getStatus());

            // voidSale(): missing ID, blank & null voidReason, and double-void rejection
            assertThrows(ValidationException.class, () -> eatSales.voidSale(999999L, "Missing ID"));
            assertThrows(ValidationException.class, () -> eatSales.voidSale(acceptedEatToday.getId(), "   "));
            assertThrows(ValidationException.class, () -> eatSales.voidSale(acceptedEatToday.getId(), null));
            eatSales.voidSale(acceptedEatToday.getId(), "Damaged weave discovered before dispatch");
            assertThrows(DuplicateOrConflictException.class,
                    () -> eatSales.voidSale(acceptedEatToday.getId(), "Duplicate void attempt"));

            // Authenticated findLedgerViews status filters (RECORDED, VOIDED, null)
            assertEquals(1, eatSales.findLedgerViews(SaleRecordStatus.RECORDED).size());
            assertEquals(1, eatSales.findLedgerViews(SaleRecordStatus.VOIDED).size());
            assertEquals(2, eatSales.findLedgerViews(null).size());
        }
    }

    @Test
    void reportsPopulatedCumulativeFilterBoundariesSummaryCrossCheckAndEndToEndCsvWork() throws Exception {
        try (Env env = openAuthenticatedEnv("reports-and-csv")) {
            List<ReportGenerator<?>> generators = env.reportService().getGenerators();
            assertEquals(4, generators.size());

            // 1. Empty-DB assertions
            ReportTableData emptyArtisans = env.reportService().generateReport(generators.get(0), null);
            assertTrue(emptyArtisans.rows().isEmpty());
            assertTrue(emptyArtisans.summaryLines().contains("Total Artisans: 0"));
            assertTrue(emptyArtisans.summaryLines().contains(ReportGenerator.ALL_TIME_SCOPE_NOTE));

            ReportTableData emptyProducts = env.reportService().generateReport(generators.get(1), null);
            assertTrue(emptyProducts.rows().isEmpty());
            assertTrue(emptyProducts.summaryLines().contains("Total Products: 0"));
            assertTrue(emptyProducts.summaryLines().contains(ReportGenerator.ALL_TIME_SCOPE_NOTE));

            ReportTableData emptyCategories = env.reportService().generateReport(generators.get(2), null);
            assertEquals(9, emptyCategories.rows().size());
            assertTrue(emptyCategories.summaryLines().contains("Total Products: 0"));
            assertTrue(emptyCategories.summaryLines().contains(ReportGenerator.ALL_TIME_SCOPE_NOTE));

            ReportTableData emptySales = env.reportService().generateReport(generators.get(3), null);
            assertTrue(emptySales.rows().isEmpty());
            assertTrue(emptySales.summaryLines().contains("Recorded Sales Count: 0"));
            assertTrue(emptySales.summaryLines().contains("Voided Sales Count (Excluded from Revenue): 0"));

            assertThrows(ValidationException.class, () -> new ReportFilter(
                    LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 1), null));

            // Seed data incl. all 6 CSV formula triggers across real persisted entities
            CraftCategory weaving = env.categoryDao().findByName("Traditional Weaving").orElseThrow();
            CraftOrigin origin = env.originService().createOrigin(new CraftOrigin(
                    null, "Addis Guild", "Addis Ababa", weaving.getId(), "", "Heritage", "Weaving",
                    ArchivalStatus.ACTIVE, null, null));
            Artisan artisan = env.artisanService().registerArtisan(new Artisan(
                    null, "", "+FormulaArtisan", "Addis Ababa", "", "Weaving", 9, "", "",
                    ArchivalStatus.ACTIVE, null, null));
            Product activeProduct = env.productService().registerProduct(new Product(
                    null, "", "=SUM(1,2),\"Quote\"\nLine", artisan.getId(), origin.getId(),
                    "@Cotton", "\tTabDesc", MoneySantim.parseEtb("1000.00"),
                    ProductStatus.ACTIVE, null, null));

            LocalDate today = LocalDate.of(2026, 12, 4);
            SaleRecord recDec01 = env.salesService().recordSale(new SaleRecord(
                    null, "", activeProduct.getId(), 2, MoneySantim.parseEtb("1000.00"), null,
                    MoneySantim.parseEtb("1400.00"), DistributionChannel.MUSEUM, "-Dest",
                    LocalDate.of(2026, 12, 1), "", SaleRecordStatus.RECORDED, "", null, null, null));
            SaleRecord recDec04 = env.salesService().recordSale(new SaleRecord(
                    null, "", activeProduct.getId(), 1, MoneySantim.parseEtb("1000.00"), null,
                    MoneySantim.parseEtb("700.00"), DistributionChannel.TOURIST, "Store",
                    today, "", SaleRecordStatus.RECORDED, "", null, null, null));
            SaleRecord voidDec04 = env.salesService().recordSale(new SaleRecord(
                    null, "SAL-2026-0099", activeProduct.getId(), 3, MoneySantim.parseEtb("1000.00"), null,
                    MoneySantim.parseEtb("2100.00"), DistributionChannel.OTHER, "",
                    today, "", SaleRecordStatus.RECORDED, "", null, null, null));
            env.salesService().voidSale(voidDec04.getId(), "-Entry\r error duplicate የጥበብ");

            // 2. Populated cumulative reports ignore date filters
            ReportFilter narrowFilter = new ReportFilter(today, today, SaleRecordStatus.VOIDED);
            ReportTableData popArtisans = env.reportService().generateReport(generators.get(0), narrowFilter);
            assertEquals(1, popArtisans.rows().size());
            assertTrue(popArtisans.rows().getFirst().contains("+FormulaArtisan"));
            assertTrue(popArtisans.rows().getFirst().contains("2,100.00 ETB"));
            assertTrue(popArtisans.summaryLines().contains("Total Recorded Artisan Earnings: 2,100.00 ETB"));

            ReportTableData popProducts = env.reportService().generateReport(generators.get(1), narrowFilter);
            assertEquals(1, popProducts.rows().size());
            assertEquals("1", popProducts.rows().getFirst().getLast()); // voidedCount == 1
            assertTrue(popProducts.summaryLines().contains("Total Voided Sales Entries: 1"));

            ReportTableData popCategories = env.reportService().generateReport(generators.get(2), narrowFilter);
            assertTrue(popCategories.summaryLines().contains("Total Recorded Sales: 2"));
            assertTrue(popCategories.summaryLines().contains("Total Recorded Sales Revenue: 3,000.00 ETB"));

            // 3. Programmatic cross-check: unfiltered SalesAndEarningsReport matches ReportQueryDao.fetchSalesAuditSummary()
            ReportGenerator<?> salesReport = generators.get(3);
            SalesAuditSummary daoSummary = env.reportQueryDao().fetchSalesAuditSummary();
            ReportTableData allSales = env.reportService().generateReport(salesReport, ReportFilter.all());
            assertEquals(3, allSales.rows().size());
            assertTrue(allSales.summaryLines().contains("Recorded Sales Count: " + daoSummary.recordedCount()));
            assertTrue(allSales.summaryLines().contains("Recorded Units Sold: " + daoSummary.recordedUnits()));
            assertTrue(allSales.summaryLines().contains("Recorded Total Revenue: " + daoSummary.recordedTotalAmount().toEtbFormatted()));
            assertTrue(allSales.summaryLines().contains("Recorded Artisan Earnings: " + daoSummary.recordedArtisanEarnings().toEtbFormatted()));
            assertTrue(allSales.summaryLines().contains("Voided Sales Count (Excluded from Revenue): " + daoSummary.voidedCount()));
            assertTrue(allSales.summaryLines().contains("Voided Units (Excluded from Revenue): " + daoSummary.voidedUnits()));
            assertTrue(allSales.summaryLines().contains("Voided Total Amount (Excluded from Revenue): " + daoSummary.voidedTotalAmount().toEtbFormatted()));

            // Inclusive exact boundary, open-ended fromDate / toDate, and VOIDED-only filters
            ReportTableData exactDec01 = env.reportService().generateReport(
                    salesReport, new ReportFilter(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1), null));
            assertEquals(1, exactDec01.rows().size());
            assertEquals(recDec01.getSaleReference(), exactDec01.rows().getFirst().getFirst());

            ReportTableData openFrom = env.reportService().generateReport(
                    salesReport, new ReportFilter(LocalDate.of(2026, 12, 4), null, null));
            assertEquals(2, openFrom.rows().size());

            ReportTableData openTo = env.reportService().generateReport(
                    salesReport, new ReportFilter(null, LocalDate.of(2026, 12, 1), null));
            assertEquals(1, openTo.rows().size());

            ReportTableData voidedOnly = env.reportService().generateReport(
                    salesReport, new ReportFilter(null, null, SaleRecordStatus.VOIDED));
            assertEquals(1, voidedOnly.rows().size());
            assertTrue(voidedOnly.rows().getFirst().contains("[VOIDED]"));
            assertTrue(voidedOnly.summaryLines().contains("Recorded Sales Count: 0"));
            assertTrue(voidedOnly.summaryLines().contains("Voided Sales Count (Excluded from Revenue): 1"));

            // 4. End-to-end DB-to-CSV export via ReportService.exportCsv(generator, filter, path)
            Path realDbCsv = tempDir.resolve("exports/sales-db.csv");
            env.reportService().exportCsv(salesReport, ReportFilter.all(), realDbCsv);
            String dbCsvText = Files.readString(realDbCsv, StandardCharsets.UTF_8);
            assertTrue(dbCsvText.contains("'+FormulaArtisan"));
            assertTrue(dbCsvText.contains("\"'=SUM(1,2),\"\"Quote\"\"\nLine\""));
            assertTrue(dbCsvText.contains("\"'-Entry\r error duplicate የጥበብ\""));
            assertTrue(dbCsvText.contains("[VOIDED]"));
            assertEquals(recDec04.getSaleReference(), "SAL-2026-0002");

            ReportTableData crafted = new ReportTableData(
                    "CSV Test",
                    List.of("=Header", "+Val", "-Min", "@At", "\tTab", "\rCr", "Ge'ez"),
                    List.of(List.of("=SUM(1,2),\"Q\"\nL", "+123", "-456", "@cmd", "\tcell", "\rcr", "የኢትዮጵያ ጥበብ")),
                    List.of("=SummaryFormula")
            );
            Path syntheticCsv = tempDir.resolve("exports/crafted.csv");
            env.reportService().exportCsv(crafted, syntheticCsv);
            String craftedText = Files.readString(syntheticCsv, StandardCharsets.UTF_8);
            assertTrue(craftedText.contains("'=Header,'+Val,'-Min,'@At,'\tTab,\"'\rCr\",Ge'ez"));
            assertTrue(craftedText.contains("\"'=SUM(1,2),\"\"Q\"\"\nL\",'+123,'-456,'@cmd,'\tcell,\"'\rcr\",የኢትዮጵያ ጥበብ"));
            assertTrue(craftedText.contains("'=SummaryFormula"));

            assertThrows(NullPointerException.class, () -> env.reportService().generateReport(null, null));
            assertThrows(ValidationException.class, () -> env.reportService().exportCsv(crafted, null));
            assertThrows(AuthorizationException.class, () -> {
                env.authService().logout();
                try {
                    env.reportService().exportCsv(salesReport, ReportFilter.all(), tempDir.resolve("exports/visitor-denied.csv"));
                } finally {
                    env.authService().login("masteradmin", "tibeb_admin_pass_2026".toCharArray());
                }
            });
        }
    }

    @Test
    void backupRestoreCoversSafetySnapshotsRejectionsPostSwapRollbackFiveSessionOutcomesAndVisitorMatrix()
            throws Exception {
        try (Env env = openAuthenticatedEnv("restore-outcomes")) {
            Path backupsDir = tempDir.resolve("candidate-backups");
            Files.createDirectories(backupsDir);

            // Seed unique artisan marker in live DB to verify preservation across failed restores
            env.artisanService().registerArtisan(new Artisan(
                    null, "ART-LIVE-0001", "Live Marker Artisan", "Amhara", "", "Weaving", 10, "", "",
                    ArchivalStatus.ACTIVE, null, null));

            // 1. Valid snapshot with admin id=1 ('masteradmin', active=1)
            Path backupSameActive = backupsDir.resolve("same-active.db");
            env.backupService().createBackup(backupSameActive);

            // 2. Snapshot where masteradmin is inactive (active=0)
            env.authService().createAdministrator("backupadmin", "Backup Admin", "harar_basketry_2026".toCharArray());
            long masterId = env.authService().getCurrentAdmin().orElseThrow().id();
            env.adminDao().updateActive(masterId, false);
            Path backupDeactivated = backupsDir.resolve("deactivated-admin.db");
            env.backupManager().createBackup(backupDeactivated);
            env.adminDao().updateActive(masterId, true);

            // 3. Null / missing backup path & corrupt non-SQLite file rejected without touching live DB or session
            assertThrows(ValidationException.class, () -> env.backupService().createBackup(null));
            assertThrows(ValidationException.class, () -> env.backupService().restoreBackup(null));
            assertThrows(ValidationException.class,
                    () -> env.backupService().restoreBackup(backupsDir.resolve("does-not-exist.db")));

            Path corruptDb = backupsDir.resolve("corrupt.db");
            Files.writeString(corruptDb, "NOT A VALID SQLITE DATABASE FILE", StandardCharsets.UTF_8);
            assertThrows(PersistenceException.class, () -> env.backupService().restoreBackup(corruptDb));
            assertTrue(env.authService().getCurrentAdmin().isPresent());
            assertTrue(env.artisanDao().findByCode("ART-LIVE-0001").isPresent());

            // 3b. Missing required table candidate rejected without touching live DB or session
            Path missingTableDb = backupsDir.resolve("missing-table.db");
            env.backupService().createBackup(missingTableDb);
            try (var conn = java.sql.DriverManager.getConnection("jdbc:sqlite:" + missingTableDb);
                 Statement st = conn.createStatement()) {
                st.execute("PRAGMA foreign_keys = OFF;");
                st.execute("DROP TABLE sales_records;");
            }
            assertThrows(PersistenceException.class, () -> env.backupService().restoreBackup(missingTableDb));
            assertTrue(env.authService().getCurrentAdmin().isPresent());
            assertTrue(env.artisanDao().findByCode("ART-LIVE-0001").isPresent());

            // 5b. Real un-mocked SQLite safety-snapshot busy-checkpoint failure (external pinned WAL snapshot
            // + uncheckpointed WAL write) aborts restore cleanly, preserving live DB AND active admin session!
            try (var lockConn = java.sql.DriverManager.getConnection("jdbc:sqlite:" + env.db().getDatabasePath());
                 Statement lockStmt = lockConn.createStatement()) {
                lockStmt.execute("BEGIN;");
                try (var rs = lockStmt.executeQuery("SELECT COUNT(*) FROM artisans")) {
                    assertTrue(rs.next());
                }
                env.artisanService().registerArtisan(new Artisan(
                        null, "ART-LIVE-WAL2", "Uncheckpointed Marker", "Amhara", "", "Weaving", 5, "", "",
                        ArchivalStatus.ACTIVE, null, null));
                try {
                    assertThrows(PersistenceException.class, () -> env.backupService().restoreBackup(backupSameActive));
                } finally {
                    lockStmt.execute("COMMIT;");
                }
            }
            assertTrue(env.authService().getCurrentAdmin().isPresent(), "Busy restore abort must keep admin session");
            assertTrue(env.artisanDao().findByCode("ART-LIVE-0001").isPresent());
            assertTrue(env.artisanDao().findByCode("ART-LIVE-WAL2").isPresent());

            // 4. Invalid user_version = 0 rejected without touching live DB or session
            Path versionZeroDb = backupsDir.resolve("v0.db");
            env.backupService().createBackup(versionZeroDb);
            try (var conn = java.sql.DriverManager.getConnection("jdbc:sqlite:" + versionZeroDb);
                 Statement st = conn.createStatement()) {
                st.execute("PRAGMA user_version = 0;");
            }
            assertThrows(PersistenceException.class, () -> env.backupService().restoreBackup(versionZeroDb));
            assertTrue(env.authService().getCurrentAdmin().isPresent());
            assertTrue(env.artisanDao().findByCode("ART-LIVE-0001").isPresent());

            // 5. Future user_version = 99 rejected without touching live DB or session
            Path futureVersionDb = backupsDir.resolve("future-version.db");
            env.backupService().createBackup(futureVersionDb);
            try (var conn = java.sql.DriverManager.getConnection("jdbc:sqlite:" + futureVersionDb);
                 Statement st = conn.createStatement()) {
                st.execute("PRAGMA user_version = 99;");
            }
            assertThrows(PersistenceException.class, () -> env.backupService().restoreBackup(futureVersionDb));
            assertTrue(env.authService().getCurrentAdmin().isPresent());
            assertTrue(env.artisanDao().findByCode("ART-LIVE-0001").isPresent());

            // 6. Simulated post-swap failure preserves live DB AND keeps active session
            BackupManager failingPostSwapBackupManager = new BackupManager(env.db()) {
                @Override
                public void restoreBackup(Path candidateBackupFile) {
                    throw new PersistenceException("Simulated post-swap rollback: live database restored");
                }
            };
            BackupService failingBackupService = new BackupService(failingPostSwapBackupManager, env.authService());
            assertThrows(PersistenceException.class, () -> failingBackupService.restoreBackup(backupSameActive));
            assertTrue(env.authService().getCurrentAdmin().isPresent());
            assertTrue(env.artisanDao().findByCode("ART-LIVE-0001").isPresent());

            // Outcome 2: deactivated admin in restored DB -> clears session to Visitor Mode & verifies safety snapshot created
            env.backupService().restoreBackup(backupDeactivated);
            assertTrue(env.authService().getCurrentAdmin().isEmpty());
            try (Stream<Path> snaps = Files.list(env.db().getBackupsDirectory())) {
                assertTrue(snaps.anyMatch(p -> p.getFileName().toString().startsWith("tibeb-pre-restore-")),
                        "Mandatory pre-restore safety snapshot must be created");
            }

            // Outcome 1: missing admin -> clears session to Visitor Mode
            env.authService().login("backupadmin", "harar_basketry_2026".toCharArray());
            env.backupService().restoreBackup(backupSameActive);
            assertTrue(env.authService().getCurrentAdmin().isEmpty());

            // Outcome 4: active matching id + case-insensitive username -> preserves session
            env.authService().login("MASTERADMIN", "tibeb_admin_pass_2026".toCharArray());
            env.backupService().restoreBackup(backupSameActive);
            assertTrue(env.authService().getCurrentAdmin().isPresent());

            // Outcome 3: matching numeric id=1 with DIFFERENT username -> clears session to Visitor Mode
            Path differentUsernameDb = backupsDir.resolve("different-username-id1.db");
            try (DatabaseManager otherDb = new DatabaseManager(tempDir.resolve("other-origin"))) {
                otherDb.initialize();
                TransactionManager otherTx = new TransactionManager(otherDb);
                AuthService otherAuth = new AuthService(new SqliteAdministratorDao(otherTx));
                otherAuth.createFirstAdministrator("differentuser", "Different User", "lalibela_cross_heritage_26".toCharArray());
                new BackupManager(otherDb).createBackup(differentUsernameDb);
            }
            env.backupService().restoreBackup(differentUsernameDb);
            assertTrue(env.authService().getCurrentAdmin().isEmpty());

            // Visitor-Mode AuthorizationException matrix across ALL read AND mutation methods (#1-#4, #9, #10)
            Artisan dummyArtisan = new Artisan(1L, "A", "B", "R", "", "C", 1, "", "", ArchivalStatus.ACTIVE, null, null);
            CraftOrigin dummyOrigin = new CraftOrigin(1L, "O", "R", 1L, "", "Culture", "", ArchivalStatus.ACTIVE, null, null);
            Product dummyProduct = new Product(1L, "S", "P", 1L, 1L, "M", "", MoneySantim.parseEtb("10.00"), ProductStatus.ACTIVE, null, null);
            ArtisanStory dummyStory = new ArtisanStory(1L, 1L, null, "T", StoryType.HERITAGE, "N", null, null);
            SaleRecord dummySale = new SaleRecord(null, "", 1L, 1, MoneySantim.parseEtb("10.00"), null, MoneySantim.ZERO, DistributionChannel.TOURIST, "", LocalDate.of(2026, 12, 4), "", SaleRecordStatus.RECORDED, "", null, null, null);

            assertThrows(AuthorizationException.class, () -> env.artisanService().suggestNextArtisanCode());
            assertThrows(AuthorizationException.class, () -> env.artisanService().registerArtisan(dummyArtisan));
            assertThrows(AuthorizationException.class, () -> env.artisanService().updateArtisan(dummyArtisan));
            assertThrows(AuthorizationException.class, () -> env.artisanService().archiveArtisan(1L));
            assertThrows(AuthorizationException.class, () -> env.artisanService().deleteArtisan(1L));
            assertThrows(AuthorizationException.class, () -> env.categoryService().addCategory("X", "Y"));
            assertThrows(AuthorizationException.class, () -> env.categoryService().renameCategory(1L, "X", "Y"));
            assertThrows(AuthorizationException.class, () -> env.categoryService().archiveCategory(1L));
            assertThrows(AuthorizationException.class, () -> env.originService().createOrigin(dummyOrigin));
            assertThrows(AuthorizationException.class, () -> env.originService().updateOrigin(dummyOrigin));
            assertThrows(AuthorizationException.class, () -> env.originService().deleteOrigin(1L));
            assertThrows(AuthorizationException.class, () -> env.productService().registerProduct(dummyProduct));
            assertThrows(AuthorizationException.class, () -> env.productService().updateProduct(dummyProduct));
            assertThrows(AuthorizationException.class, () -> env.productService().deleteProduct(1L));
            assertThrows(AuthorizationException.class, () -> env.storyService().createStory(dummyStory));
            assertThrows(AuthorizationException.class, () -> env.storyService().updateStory(dummyStory));
            assertThrows(AuthorizationException.class, () -> env.storyService().deleteStory(1L));
            assertThrows(AuthorizationException.class, () -> env.salesService().recordSale(dummySale));
            assertThrows(AuthorizationException.class, () -> env.salesService().voidSale(1L, "Reason"));
            assertThrows(AuthorizationException.class, () -> env.salesService().findLedgerViews(null));
            assertThrows(AuthorizationException.class, () -> env.reportService().getGenerators());
            assertThrows(AuthorizationException.class,
                    () -> env.reportService().exportCsv(new ReportTableData("T", List.of("A"), List.of(), List.of()), tempDir.resolve("denied.csv")));
            assertThrows(AuthorizationException.class, () -> env.backupService().createBackup(backupsDir.resolve("denied.db")));
            assertThrows(AuthorizationException.class, () -> env.backupService().restoreBackup(backupSameActive));
        }
    }
}
