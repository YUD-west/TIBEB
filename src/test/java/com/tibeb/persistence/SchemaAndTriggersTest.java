package com.tibeb.persistence;

import com.tibeb.domain.Administrator;
import com.tibeb.domain.ArchivalStatus;
import com.tibeb.domain.Artisan;
import com.tibeb.domain.ArtisanStory;
import com.tibeb.domain.CraftCategory;
import com.tibeb.domain.CraftOrigin;
import com.tibeb.domain.DigitalIdentity;
import com.tibeb.domain.DistributionChannel;
import com.tibeb.domain.DuplicateOrConflictException;
import com.tibeb.domain.IdentityStatus;
import com.tibeb.domain.MoneySantim;
import com.tibeb.domain.Product;
import com.tibeb.domain.ProductStatus;
import com.tibeb.domain.SaleRecord;
import com.tibeb.domain.StoryType;
import com.tibeb.domain.ValidationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SchemaAndTriggersTest {

    @TempDir
    Path tempDir;

    private DatabaseManager db;
    private TransactionManager tx;
    private SqliteArtisanDao artisanDao;
    private SqliteCraftCategoryDao categoryDao;
    private SqliteCraftOriginDao originDao;
    private SqliteProductDao productDao;
    private SqliteArtisanStoryDao storyDao;
    private SqliteDigitalIdentityDao identityDao;
    private SqliteSaleRecordDao saleDao;
    private SqliteAdministratorDao adminDao;

    @BeforeEach
    void setUp() {
        db = new DatabaseManager(tempDir);
        db.initialize();
        tx = new TransactionManager(db);
        artisanDao = new SqliteArtisanDao(tx);
        categoryDao = new SqliteCraftCategoryDao(tx);
        originDao = new SqliteCraftOriginDao(tx);
        productDao = new SqliteProductDao(tx);
        storyDao = new SqliteArtisanStoryDao(tx);
        identityDao = new SqliteDigitalIdentityDao(tx);
        saleDao = new SqliteSaleRecordDao(tx);
        adminDao = new SqliteAdministratorDao(tx);
    }

    @AfterEach
    void tearDown() {
        if (db != null) {
            db.close();
        }
    }

    @Test
    void initializesEmptyOperationalTablesWithStandardCategoriesWalAndForeignKeys() throws Exception {
        assertEquals(9, categoryDao.findAll().size());
        assertTrue(artisanDao.findAll().isEmpty());
        assertTrue(originDao.findAll().isEmpty());
        assertTrue(productDao.findAll().isEmpty());
        assertTrue(storyDao.findAll().isEmpty());
        assertTrue(identityDao.findAll().isEmpty());
        assertTrue(saleDao.findAll().isEmpty());
        assertEquals(0L, adminDao.countAll());

        try (Connection conn = db.openConnection();
             Statement stmt = conn.createStatement()) {
            try (ResultSet rs = stmt.executeQuery("PRAGMA foreign_keys;")) {
                assertTrue(rs.next());
                assertEquals(1, rs.getInt(1));
            }
            try (ResultSet rs = stmt.executeQuery("PRAGMA journal_mode;")) {
                assertTrue(rs.next());
                assertEquals("wal", rs.getString(1).toLowerCase());
            }
            try (ResultSet rs = stmt.executeQuery("PRAGMA user_version;")) {
                assertTrue(rs.next());
                assertEquals(SchemaMigrator.TARGET_VERSION, rs.getInt(1));
            }
        }
    }

    @Test
    void enforcesArchivedCategoryOriginAndArtisanTriggersIncludingOriginReactivation() {
        CraftCategory cat = categoryDao.insert(new CraftCategory(
                null, "Custom Fiber", "Test", false, ArchivalStatus.ACTIVE, null, null));
        CraftOrigin origin = originDao.insert(new CraftOrigin(
                null, "Dorze", "South Ethiopia", cat.getId(), cat.getName(),
                "Weaving heritage", "Pit loom", ArchivalStatus.ACTIVE, null, null));
        Artisan artisan = artisanDao.insert(new Artisan(
                null, "ART-1", "Abebe Bekele", "Amhara", "Gondar", "Weaving", 12,
                "", "", ArchivalStatus.ACTIVE, null, null));

        // Archive category while origin remains ACTIVE -> product insert must fail
        categoryDao.updateStatus(cat.getId(), ArchivalStatus.ARCHIVED);
        Product blockedByCategory = new Product(
                null, "SKU-1", "Gabi", artisan.getId(), origin.getId(),
                "Cotton", "", MoneySantim.parseEtb("1200.00"), ProductStatus.ACTIVE, null, null);
        assertThrows(DuplicateOrConflictException.class, () -> productDao.insert(blockedByCategory));

        // trg_origin_active_category_ins: inserting origin under archived category fails
        CraftOrigin blockedOriginIns = new CraftOrigin(
                null, "New Town", "South Ethiopia", cat.getId(), cat.getName(),
                "Heritage", "Loom", ArchivalStatus.ACTIVE, null, null);
        assertThrows(DuplicateOrConflictException.class, () -> originDao.insert(blockedOriginIns));

        // trg_origin_active_category_upd: reassigning origin to archived category fails
        CraftCategory activeCat2 = categoryDao.findByName("Pottery").orElseThrow();
        CraftOrigin origin2 = originDao.insert(new CraftOrigin(
                null, "Kechene", "Addis Ababa", activeCat2.getId(), activeCat2.getName(),
                "Clay tradition", "Handbuilt", ArchivalStatus.ACTIVE, null, null));
        origin2.setCraftCategoryId(cat.getId());
        assertThrows(DuplicateOrConflictException.class, () -> originDao.update(origin2));

        // Archived origin cannot be reactivated while its category is ARCHIVED
        originDao.updateStatus(origin.getId(), ArchivalStatus.ARCHIVED);
        assertThrows(DuplicateOrConflictException.class,
                () -> originDao.updateStatus(origin.getId(), ArchivalStatus.ACTIVE));

        // Reactivate category, then origin -> product insert succeeds
        categoryDao.updateStatus(cat.getId(), ArchivalStatus.ACTIVE);
        originDao.updateStatus(origin.getId(), ArchivalStatus.ACTIVE);
        Product created = productDao.insert(blockedByCategory);

        // trg_product_active_refs_upd: reassigning origin to archived origin or origin with archived category fails
        originDao.updateStatus(origin2.getId(), ArchivalStatus.ARCHIVED);
        created.setOriginId(origin2.getId());
        assertThrows(DuplicateOrConflictException.class, () -> productDao.update(created));

        originDao.updateStatus(origin2.getId(), ArchivalStatus.ACTIVE);
        categoryDao.updateStatus(activeCat2.getId(), ArchivalStatus.ARCHIVED);
        assertThrows(DuplicateOrConflictException.class, () -> productDao.update(created));
        categoryDao.updateStatus(activeCat2.getId(), ArchivalStatus.ACTIVE);
        created.setOriginId(origin.getId());

        // Archived artisan cannot receive new product or product reassignment
        Artisan archivedArtisan = artisanDao.insert(new Artisan(
                null, "ART-2", "Tigist Tadesse", "Oromia", "Jimma", "Pottery", 5,
                "", "", ArchivalStatus.ARCHIVED, null, null));
        Product blockedByArtisan = new Product(
                null, "SKU-2", "Jebena", archivedArtisan.getId(), origin.getId(),
                "Clay", "", MoneySantim.parseEtb("500.00"), ProductStatus.ACTIVE, null, null);
        assertThrows(DuplicateOrConflictException.class, () -> productDao.insert(blockedByArtisan));

        created.setArtisanId(archivedArtisan.getId());
        assertThrows(DuplicateOrConflictException.class, () -> productDao.update(created));
    }

    @Test
    void enforcesOptionAProductArtisanImmutabilityAndStoryOwnershipTriggers() {
        CraftCategory cat = categoryDao.findAll().getFirst();
        CraftOrigin origin = originDao.insert(new CraftOrigin(
                null, "Axum", "Tigray", cat.getId(), cat.getName(),
                "Ancient craft", "Handwork", ArchivalStatus.ACTIVE, null, null));
        Artisan artA = artisanDao.insert(new Artisan(
                null, "ART-A", "Artisan A", "Tigray", "Axum", "Metalwork", 10,
                "", "", ArchivalStatus.ACTIVE, null, null));
        Artisan artB = artisanDao.insert(new Artisan(
                null, "ART-B", "Artisan B", "Tigray", "Axum", "Metalwork", 8,
                "", "", ArchivalStatus.ACTIVE, null, null));

        Product p = productDao.insert(new Product(
                null, "SKU-A", "Cross", artA.getId(), origin.getId(),
                "Brass", "", MoneySantim.parseEtb("900.00"), ProductStatus.ACTIVE, null, null));

        // Pre-sale, pre-story reassignment succeeds
        p.setArtisanId(artB.getId());
        productDao.update(p);
        p.setArtisanId(artA.getId());
        productDao.update(p);

        // Mismatched story (artB linked to artA's product) is blocked
        ArtisanStory mismatched = new ArtisanStory(
                null, artB.getId(), p.getId(), "Mismatch", StoryType.HERITAGE, "Text", null, null);
        assertThrows(DuplicateOrConflictException.class, () -> storyDao.insert(mismatched));

        // Valid product-linked story on artA blocks reassigning p.artisanId (Confirmed Option A)
        ArtisanStory validStory = storyDao.insert(new ArtisanStory(
                null, artA.getId(), p.getId(), "Lineage", StoryType.BACKGROUND, "Family craft", null, null));

        // trg_story_product_artisan_upd: updating story to mismatched artisan/product is blocked
        ArtisanStory artBStory = storyDao.insert(new ArtisanStory(
                null, artB.getId(), null, "ArtB Bio", StoryType.BACKGROUND, "Background", null, null));
        artBStory.setProductId(p.getId());
        assertThrows(DuplicateOrConflictException.class, () -> storyDao.update(artBStory));

        validStory.setArtisanId(artB.getId());
        assertThrows(DuplicateOrConflictException.class, () -> storyDao.update(validStory));
        validStory.setArtisanId(artA.getId());

        p.setArtisanId(artB.getId());
        assertThrows(DuplicateOrConflictException.class, () -> productDao.update(p));

        // Removing the product-linked story allows pre-sale reassignment, then a sale permanently locks it
        storyDao.deleteById(validStory.getId());
        p.setArtisanId(artB.getId());
        productDao.update(p);

        saleDao.insert(new SaleRecord(
                null, "SAL-1", p.getId(), 1, MoneySantim.parseEtb("900.00"), null,
                MoneySantim.parseEtb("800.00"), DistributionChannel.TOURIST, "Addis",
                LocalDate.of(2026, 12, 3), "", null, "", null, null, null));

        p.setArtisanId(artA.getId());
        assertThrows(DuplicateOrConflictException.class, () -> productDao.update(p));
    }

    @Test
    void protectsHistoricalStoriesDigitalIdentitiesAndAppendOnlySales() throws Exception {
        CraftCategory cat = categoryDao.findAll().getFirst();
        CraftOrigin origin = originDao.insert(new CraftOrigin(
                null, "Lalibelа", "Amhara", cat.getId(), cat.getName(),
                "Woodwork heritage", "Carving", ArchivalStatus.ACTIVE, null, null));
        Artisan artisan = artisanDao.insert(new Artisan(
                null, "ART-10", "Dawit Hailu", "Amhara", "Lalibela", "Carving", 15,
                "", "", ArchivalStatus.ACTIVE, null, null));

        // Story protects artisan from deletion (ON DELETE RESTRICT)
        ArtisanStory generalStory = storyDao.insert(new ArtisanStory(
                null, artisan.getId(), null, "Master Carver", StoryType.BACKGROUND, "20 years carving", null, null));
        assertThrows(DuplicateOrConflictException.class, () -> artisanDao.deleteById(artisan.getId()));

        // Unused product deletion sets product-linked story product_id = NULL rather than deleting story
        Product draft = productDao.insert(new Product(
                null, "SKU-DRAFT", "Draft Bowl", artisan.getId(), origin.getId(),
                "Olive wood", "", MoneySantim.parseEtb("400.00"), ProductStatus.ACTIVE, null, null));
        ArtisanStory draftStory = storyDao.insert(new ArtisanStory(
                null, artisan.getId(), draft.getId(), "Carving Steps", StoryType.TECHNIQUE, "Hand chisels", null, null));
        productDao.deleteById(draft.getId());
        ArtisanStory preserved = storyDao.findById(draftStory.getId()).orElseThrow();
        assertNull(preserved.getProductId());
        assertEquals(artisan.getId(), preserved.getArtisanId());

        // Digital identity protects product via ON DELETE RESTRICT & blocks reactivation while ARCHIVED
        Product active = productDao.insert(new Product(
                null, "SKU-LIVE", "Olive Cross", artisan.getId(), origin.getId(),
                "Olive wood", "", MoneySantim.parseEtb("1500.00"), ProductStatus.ACTIVE, null, null));
        String checksum = "a".repeat(64);
        DigitalIdentity id = identityDao.insert(new DigitalIdentity(
                null, active.getId(), "TIBEB-2026-000001", "TIBEB PASSPORT", checksum,
                IdentityStatus.ACTIVE, Instant.now(), Instant.now()));
        assertThrows(DuplicateOrConflictException.class, () -> productDao.deleteById(active.getId()));

        // Passport code immutable via raw SQL trigger test
        assertThrows(DuplicateOrConflictException.class, () -> tx.inWriteTransactionVoid(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE digital_identities SET passport_code = 'TIBEB-MOD' WHERE id = ?")) {
                ps.setLong(1, id.getId());
                ps.executeUpdate();
            }
        }));

        // Multi-byte UTF-8 QR byte limit enforced by SQLite CHECK
        String over850Bytes = "\u12A0".repeat(300); // 300 Ethiopic chars = 900 UTF-8 bytes
        assertTrue(over850Bytes.getBytes(StandardCharsets.UTF_8).length > 850);
        assertThrows(ValidationException.class, () -> identityDao.updatePayloadAndChecksum(
                id.getId(), over850Bytes, checksum));

        // Revoked identity cannot reactivate while product is ARCHIVED
        identityDao.updateStatus(id.getId(), IdentityStatus.REVOKED);
        productDao.updateStatus(active.getId(), ProductStatus.ARCHIVED);
        assertThrows(DuplicateOrConflictException.class,
                () -> identityDao.updateStatus(id.getId(), IdentityStatus.ACTIVE));

        // Sales require ACTIVE product (UNAVAILABLE & ARCHIVED blocked)
        assertThrows(DuplicateOrConflictException.class, () -> saleDao.insert(new SaleRecord(
                null, "SAL-ARC", active.getId(), 1, MoneySantim.parseEtb("1500.00"), null,
                MoneySantim.parseEtb("1200.00"), DistributionChannel.MUSEUM, "Addis",
                LocalDate.of(2026, 12, 3), "", null, "", null, null, null)));

        productDao.updateStatus(active.getId(), ProductStatus.UNAVAILABLE);
        assertThrows(DuplicateOrConflictException.class, () -> saleDao.insert(new SaleRecord(
                null, "SAL-UNAV", active.getId(), 1, MoneySantim.parseEtb("1500.00"), null,
                MoneySantim.parseEtb("1200.00"), DistributionChannel.MUSEUM, "Addis",
                LocalDate.of(2026, 12, 3), "", null, "", null, null, null)));

        // Record valid sale, void it with admin, verify append-only protections
        productDao.updateStatus(active.getId(), ProductStatus.ACTIVE);
        Administrator admin = adminDao.insert(new Administrator(
                null, "rootadmin", "pbkdf2_sha256$600000$salt$hash", "Lead Admin",
                true, 0, null, null, null));
        SaleRecord sale = saleDao.insert(new SaleRecord(
                null, "SAL-OK", active.getId(), 2, MoneySantim.parseEtb("1500.00"), null,
                MoneySantim.parseEtb("2500.00"), DistributionChannel.EXPORTER, "Paris",
                LocalDate.of(2026, 12, 3), "", null, "", null, null, null));
        assertEquals(300_000L, sale.getTotalAmount().getSantim());

        // Cannot delete or mutate core sale fields (including artisan_earning_santim)
        assertThrows(DuplicateOrConflictException.class, () -> tx.inWriteTransactionVoid(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("DELETE FROM sales_records WHERE id = ?")) {
                ps.setLong(1, sale.getId());
                ps.executeUpdate();
            }
        }));
        assertThrows(DuplicateOrConflictException.class, () -> tx.inWriteTransactionVoid(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE sales_records SET quantity = 5 WHERE id = ?")) {
                ps.setLong(1, sale.getId());
                ps.executeUpdate();
            }
        }));
        assertThrows(DuplicateOrConflictException.class, () -> tx.inWriteTransactionVoid(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE sales_records SET artisan_earning_santim = 100 WHERE id = ?")) {
                ps.setLong(1, sale.getId());
                ps.executeUpdate();
            }
        }));

        // Voiding succeeds, and cannot un-void or mutate void_reason on an already-VOIDED sale
        saleDao.voidSale(sale.getId(), "Entered wrong quantity", Instant.now(), admin.getId());
        assertThrows(DuplicateOrConflictException.class, () -> tx.inWriteTransactionVoid(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE sales_records SET record_status = 'RECORDED' WHERE id = ?")) {
                ps.setLong(1, sale.getId());
                ps.executeUpdate();
            }
        }));
        assertThrows(DuplicateOrConflictException.class, () -> tx.inWriteTransactionVoid(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE sales_records SET void_reason = 'Rewritten reason' WHERE id = ?")) {
                ps.setLong(1, sale.getId());
                ps.executeUpdate();
            }
        }));

        // Last active administrator cannot be deactivated or deleted
        assertThrows(DuplicateOrConflictException.class, () -> adminDao.updateActive(admin.getId(), false));
        assertThrows(DuplicateOrConflictException.class, () -> tx.inWriteTransactionVoid(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("DELETE FROM administrators WHERE id = ?")) {
                ps.setLong(1, admin.getId());
                ps.executeUpdate();
            }
        }));
    }

    @Test
    void enforcesAllRemainingOnDeleteRestrictEdgesRawSqlCheckBoundsAndCaseInsensitiveUniqueness() {
        CraftCategory customCat = categoryDao.insert(new CraftCategory(
                null, "Horn Carving", "Custom", false, ArchivalStatus.ACTIVE, null, null));
        CraftOrigin origin = originDao.insert(new CraftOrigin(
                null, "Gojjam", "Amhara", customCat.getId(), customCat.getName(),
                "Horn vessels", "Shaping", ArchivalStatus.ACTIVE, null, null));
        Artisan artisan = artisanDao.insert(new Artisan(
                null, "ART-FK", "Bekele Girma", "Amhara", "Debre Markos", "Carving", 11,
                "", "", ArchivalStatus.ACTIVE, null, null));
        Product product = productDao.insert(new Product(
                null, "SKU-FK", "Horn Cup", artisan.getId(), origin.getId(),
                "Cow horn", "", MoneySantim.parseEtb("600.00"), ProductStatus.ACTIVE, null, null));

        // ON DELETE RESTRICT: products -> artisans, products -> craft_origins, craft_origins -> craft_categories
        assertThrows(DuplicateOrConflictException.class, () -> artisanDao.deleteById(artisan.getId()));
        assertThrows(DuplicateOrConflictException.class, () -> originDao.deleteById(origin.getId()));
        assertThrows(DuplicateOrConflictException.class, () -> tx.inWriteTransactionVoid(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("DELETE FROM craft_categories WHERE id = ?")) {
                ps.setLong(1, customCat.getId());
                ps.executeUpdate();
            }
        }));

        Administrator admin1 = adminDao.insert(new Administrator(
                null, "adminOne", "pbkdf2_sha256$600000$s$h", "Admin One", true, 0, null, null, null));
        Administrator admin2 = adminDao.insert(new Administrator(
                null, "adminTwo", "pbkdf2_sha256$600000$s$h", "Admin Two", true, 0, null, null, null));

        SaleRecord sale = saleDao.insert(new SaleRecord(
                null, "SAL-FK", product.getId(), 1, MoneySantim.parseEtb("600.00"), null,
                MoneySantim.parseEtb("500.00"), DistributionChannel.LOCAL_SHOP, "Addis",
                LocalDate.of(2026, 12, 4), "", null, "", null, null, null));
        saleDao.voidSale(sale.getId(), "Audit test", Instant.now(), admin1.getId());

        // ON DELETE RESTRICT: sales_records -> products, and sales_records.voided_by_admin_id -> administrators
        assertThrows(DuplicateOrConflictException.class, () -> productDao.deleteById(product.getId()));
        assertThrows(DuplicateOrConflictException.class, () -> tx.inWriteTransactionVoid(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("DELETE FROM administrators WHERE id = ?")) {
                ps.setLong(1, admin1.getId());
                ps.executeUpdate();
            }
        }));
        assertEquals(2L, adminDao.countActive());
        assertEquals(admin2.getUsername(), adminDao.findByUsername("ADMINTWO").orElseThrow().getUsername());

        // UNIQUE COLLATE NOCASE collisions
        assertThrows(DuplicateOrConflictException.class, () -> artisanDao.insert(new Artisan(
                null, "art-fk", "Other", "Amhara", "", "Carving", 1, "", "", ArchivalStatus.ACTIVE, null, null)));
        assertThrows(DuplicateOrConflictException.class, () -> productDao.insert(new Product(
                null, "sku-fk", "Other", artisan.getId(), origin.getId(), "Wood", "",
                MoneySantim.parseEtb("100.00"), ProductStatus.ACTIVE, null, null)));
        assertThrows(DuplicateOrConflictException.class, () -> categoryDao.insert(new CraftCategory(
                null, "horn carving", "Dup", false, ArchivalStatus.ACTIVE, null, null)));
        assertThrows(DuplicateOrConflictException.class, () -> adminDao.insert(new Administrator(
                null, "ADMINONE", "hash", "Dup", true, 0, null, null, null)));

        // Raw SQL CHECK constraints bypassing Java domain validation
        assertThrows(ValidationException.class, () -> tx.inWriteTransactionVoid(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO products (product_sku, name, artisan_id, origin_id, materials, description, unit_price_santim, status, created_at, updated_at) VALUES ('SKU-OVF', 'TooExpensive', ?, ?, 'Gold', '', 10000000001, 'ACTIVE', ?, ?)")) {
                ps.setLong(1, artisan.getId());
                ps.setLong(2, origin.getId());
                ps.setString(3, Instant.now().toString());
                ps.setString(4, Instant.now().toString());
                ps.executeUpdate();
            }
        }));
        assertThrows(ValidationException.class, () -> tx.inWriteTransactionVoid(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO sales_records (sale_reference, product_id, quantity, unit_price_santim, artisan_earning_santim, distribution_channel, destination_info, sale_date, notes, record_status, void_reason, voided_at, voided_by_admin_id, created_at) VALUES ('SAL-QTY', ?, 1000001, 100, 100, 'TOURIST', '', '2026-12-04', '', 'RECORDED', '', NULL, NULL, ?)")) {
                ps.setLong(1, product.getId());
                ps.setString(2, Instant.now().toString());
                ps.executeUpdate();
            }
        }));
        assertThrows(ValidationException.class, () -> tx.inWriteTransactionVoid(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO sales_records (sale_reference, product_id, quantity, unit_price_santim, artisan_earning_santim, distribution_channel, destination_info, sale_date, notes, record_status, void_reason, voided_at, voided_by_admin_id, created_at) VALUES ('SAL-PRC', ?, 1, 10000000001, 100, 'TOURIST', '', '2026-12-04', '', 'RECORDED', '', NULL, NULL, ?)")) {
                ps.setLong(1, product.getId());
                ps.setString(2, Instant.now().toString());
                ps.executeUpdate();
            }
        }));
        assertThrows(ValidationException.class, () -> tx.inWriteTransactionVoid(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO sales_records (sale_reference, product_id, quantity, unit_price_santim, artisan_earning_santim, distribution_channel, destination_info, sale_date, notes, record_status, void_reason, voided_at, voided_by_admin_id, created_at) VALUES ('SAL-EARN', ?, 2, 500, 1001, 'TOURIST', '', '2026-12-04', '', 'RECORDED', '', NULL, NULL, ?)")) {
                ps.setLong(1, product.getId());
                ps.setString(2, Instant.now().toString());
                ps.executeUpdate();
            }
        }));
        String over850Bytes = "\u12A0".repeat(300); // 900 UTF-8 bytes
        assertThrows(ValidationException.class, () -> tx.inWriteTransactionVoid(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO digital_identities (product_id, passport_code, qr_payload, payload_checksum, status, issued_at, updated_at) VALUES (?, 'TIBEB-RAW-1', ?, ?, 'ACTIVE', ?, ?)")) {
                ps.setLong(1, product.getId());
                ps.setString(2, over850Bytes);
                ps.setString(3, "c".repeat(64));
                ps.setString(4, Instant.now().toString());
                ps.setString(5, Instant.now().toString());
                ps.executeUpdate();
            }
        }));

        // Additional raw SQL CHECK constraints: quantity <= 0, invalid sale_date GLOB, years_experience bounds, void metadata consistency
        assertThrows(ValidationException.class, () -> tx.inWriteTransactionVoid(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO sales_records (sale_reference, product_id, quantity, unit_price_santim, artisan_earning_santim, distribution_channel, destination_info, sale_date, notes, record_status, void_reason, voided_at, voided_by_admin_id, created_at) VALUES ('SAL-ZERO', ?, 0, 100, 0, 'TOURIST', '', '2026-12-04', '', 'RECORDED', '', NULL, NULL, ?)")) {
                ps.setLong(1, product.getId());
                ps.setString(2, Instant.now().toString());
                ps.executeUpdate();
            }
        }));
        assertThrows(ValidationException.class, () -> tx.inWriteTransactionVoid(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO sales_records (sale_reference, product_id, quantity, unit_price_santim, artisan_earning_santim, distribution_channel, destination_info, sale_date, notes, record_status, void_reason, voided_at, voided_by_admin_id, created_at) VALUES ('SAL-BADDATE', ?, 1, 100, 50, 'TOURIST', '', '12/04/2026', '', 'RECORDED', '', NULL, NULL, ?)")) {
                ps.setLong(1, product.getId());
                ps.setString(2, Instant.now().toString());
                ps.executeUpdate();
            }
        }));
        assertThrows(ValidationException.class, () -> tx.inWriteTransactionVoid(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO sales_records (sale_reference, product_id, quantity, unit_price_santim, artisan_earning_santim, distribution_channel, destination_info, sale_date, notes, record_status, void_reason, voided_at, voided_by_admin_id, created_at) VALUES ('SAL-BADVOID1', ?, 1, 100, 50, 'TOURIST', '', '2026-12-04', '', 'RECORDED', 'Unexpected reason', NULL, NULL, ?)")) {
                ps.setLong(1, product.getId());
                ps.setString(2, Instant.now().toString());
                ps.executeUpdate();
            }
        }));
        assertThrows(ValidationException.class, () -> tx.inWriteTransactionVoid(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO sales_records (sale_reference, product_id, quantity, unit_price_santim, artisan_earning_santim, distribution_channel, destination_info, sale_date, notes, record_status, void_reason, voided_at, voided_by_admin_id, created_at) VALUES ('SAL-BADVOID2', ?, 1, 100, 50, 'TOURIST', '', '2026-12-04', '', 'VOIDED', '', ?, ?, ?)")) {
                ps.setLong(1, product.getId());
                ps.setString(2, Instant.now().toString());
                ps.setLong(3, admin1.getId());
                ps.setString(4, Instant.now().toString());
                ps.executeUpdate();
            }
        }));
        assertThrows(ValidationException.class, () -> tx.inWriteTransactionVoid(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO artisans (artisan_code, full_name, region, town_or_community, craft_specialty, years_experience, background_bio, contact_info, status, created_at, updated_at) VALUES ('ART-YRS-NEG', 'Test', 'Amhara', '', 'Weaving', -1, '', '', 'ACTIVE', ?, ?)")) {
                ps.setString(1, Instant.now().toString());
                ps.setString(2, Instant.now().toString());
                ps.executeUpdate();
            }
        }));
        assertThrows(ValidationException.class, () -> tx.inWriteTransactionVoid(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO artisans (artisan_code, full_name, region, town_or_community, craft_specialty, years_experience, background_bio, contact_info, status, created_at, updated_at) VALUES ('ART-YRS-HI', 'Test', 'Amhara', '', 'Weaving', 101, '', '', 'ACTIVE', ?, ?)")) {
                ps.setString(1, Instant.now().toString());
                ps.setString(2, Instant.now().toString());
                ps.executeUpdate();
            }
        }));
    }
}
