package com.tibeb.service;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.Result;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.tibeb.domain.ArchivalStatus;
import com.tibeb.domain.Artisan;
import com.tibeb.domain.ArtisanStory;
import com.tibeb.domain.AuthorizationException;
import com.tibeb.domain.CatalogueFilter;
import com.tibeb.domain.CraftCategory;
import com.tibeb.domain.CraftOrigin;
import com.tibeb.domain.DigitalIdentity;
import com.tibeb.domain.DuplicateOrConflictException;
import com.tibeb.domain.IdentityStatus;
import com.tibeb.domain.MoneySantim;
import com.tibeb.domain.PersistenceException;
import com.tibeb.domain.Product;
import com.tibeb.domain.ProductPassportView;
import com.tibeb.domain.ProductStatus;
import com.tibeb.domain.StoryType;
import com.tibeb.domain.ValidationException;
import com.tibeb.persistence.AdministratorDao;
import com.tibeb.persistence.ArtisanDao;
import com.tibeb.persistence.ArtisanStoryDao;
import com.tibeb.persistence.CatalogueQueryDao;
import com.tibeb.persistence.CraftCategoryDao;
import com.tibeb.persistence.CraftOriginDao;
import com.tibeb.persistence.DatabaseManager;
import com.tibeb.persistence.DigitalIdentityDao;
import com.tibeb.persistence.PassportQueryDao;
import com.tibeb.persistence.ProductDao;
import com.tibeb.persistence.SqliteAdministratorDao;
import com.tibeb.persistence.SqliteArtisanDao;
import com.tibeb.persistence.SqliteArtisanStoryDao;
import com.tibeb.persistence.SqliteCatalogueQueryDao;
import com.tibeb.persistence.SqliteCraftCategoryDao;
import com.tibeb.persistence.SqliteCraftOriginDao;
import com.tibeb.persistence.SqliteDigitalIdentityDao;
import com.tibeb.persistence.SqlitePassportQueryDao;
import com.tibeb.persistence.SqliteProductDao;
import com.tibeb.persistence.TransactionManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class QrCanonicalizationAndServiceTest {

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
            DigitalIdentityDao identityDao,
            PassportQueryDao passportQueryDao,
            CatalogueQueryDao catalogueQueryDao,
            AuthService authService,
            OfflinePassportQrFormatter formatter,
            DigitalIdentityService identityService,
            QrCodeService qrCodeService,
            ProductStoryAccessService storyAccessService,
            CatalogueService catalogueService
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
        DigitalIdentityDao identityDao = new SqliteDigitalIdentityDao(tx);
        PassportQueryDao passportQueryDao = new SqlitePassportQueryDao(tx);
        CatalogueQueryDao catalogueQueryDao = new SqliteCatalogueQueryDao(tx);

        AuthService auth = new AuthService(adminDao);
        auth.createFirstAdministrator("adminqr", "QR Admin", "tigray_weaving_master_12".toCharArray());
        auth.login("adminqr", "tigray_weaving_master_12".toCharArray());

        OfflinePassportQrFormatter formatter = new OfflinePassportQrFormatter();
        DigitalIdentityService identityService = new DigitalIdentityService(
                identityDao, passportQueryDao, productDao, storyDao, formatter, auth);
        QrCodeService qrCodeService = new QrCodeService(identityService, auth);
        ProductStoryAccessService storyAccessService = new ProductStoryAccessService(passportQueryDao);
        CatalogueService catalogueService = new CatalogueService(
                catalogueQueryDao, categoryDao, originDao, artisanDao);

        return new Env(db, tx, adminDao, artisanDao, categoryDao, originDao, productDao, storyDao,
                identityDao, passportQueryDao, catalogueQueryDao, auth, formatter, identityService,
                qrCodeService, storyAccessService, catalogueService);
    }

    @Test
    void formatterEnforces9LinesNoTrailingLfEmptyTownNfcEquivalenceAndSurrogateSafe850Bytes() {
        OfflinePassportQrFormatter formatter = new OfflinePassportQrFormatter();

        // 1. Exact 9 lines, no trailing \n, zero \r, empty town omits ", "
        PassportSnapshot emptyTown = new PassportSnapshot(
                "TIBEB-2026-000001",
                "Dorze\r\nShamma\tCloth",
                "Aster Kebede",
                "   ",
                "South Ethiopia",
                "Dorze",
                "Gamo",
                "Traditional Weaving",
                "Hand-spun cotton",
                "Line1\nLine2\r\n\tHeritage story."
        );
        String formatted = formatter.format(emptyTown);
        assertFalse(formatted.endsWith("\n"), "Must not have trailing LF");
        assertFalse(formatted.contains("\r"), "Must not contain CR");
        String[] lines = formatted.split("\n", -1);
        assertEquals(9, lines.length);
        assertEquals("TIBEB DIGITAL PRODUCT PASSPORT", lines[0]);
        assertEquals("Passport ID: TIBEB-2026-000001", lines[1]);
        assertEquals("Product: Dorze Shamma Cloth", lines[2]);
        assertEquals("Artisan: Aster Kebede (South Ethiopia)", lines[3]);
        assertEquals("Origin: Dorze, Gamo", lines[4]);
        assertEquals("Craft Category: Traditional Weaving", lines[5]);
        assertEquals("Materials: Hand-spun cotton", lines[6]);
        assertEquals("Story: Line1 Line2 Heritage story.", lines[7]);
        assertEquals("TIBEB Desktop Lookup: TIBEB-2026-000001", lines[8]);

        // Non-empty town formats <town>, <region>
        PassportSnapshot withTown = new PassportSnapshot(
                "TIBEB-2026-000002", "Shamma", "Aster Kebede", "Arba Minch", "South Ethiopia",
                "Dorze", "Gamo", "Traditional Weaving", "Cotton", "");
        String withTownFormatted = formatter.format(withTown);
        String[] townLines = withTownFormatted.split("\n", -1);
        assertEquals("Artisan: Aster Kebede (Arba Minch, South Ethiopia)", townLines[3]);
        assertEquals("Story: " + OfflinePassportQrFormatter.DEFAULT_STORY, townLines[7]);

        // 2. NFD vs NFC checksum equivalence
        PassportSnapshot nfdSnapshot = new PassportSnapshot(
                "TIBEB-2026-000003", "Cafe\u0301 Cloth", "Hanna\u0020Beleke", "Gondar", "Amhara",
                "Gondar\u0065\u0301", "Amhara", "Traditional Weaving", "Natural\u0020cotton", "Cafe\u0301 weave.");
        PassportSnapshot nfcSnapshot = new PassportSnapshot(
                "TIBEB-2026-000003", "Caf\u00E9 Cloth", "Hanna Beleke", "Gondar", "Amhara",
                "Gondar\u00E9", "Amhara", "Traditional Weaving", "Natural cotton", "Caf\u00E9 weave.");
        String pNfd = formatter.format(nfdSnapshot);
        String pNfc = formatter.format(nfcSnapshot);
        assertEquals(pNfc, pNfd);
        assertEquals(OfflinePassportQrFormatter.sha256Hex(pNfc), OfflinePassportQrFormatter.sha256Hex(pNfd));
        assertEquals(64, OfflinePassportQrFormatter.sha256Hex(pNfc).length());

        // 3. Per-field byte caps & <= 850B surrogate-pair + 3-byte Ge'ez truncation safety
        String geezWord = "የኢትዮጵያሸማ "; // 3-byte Ge'ez chars
        String emojiSurrogates = "\uD83E\uDDF5\uD83C\uDFA8"; // 4-byte surrogate pairs
        PassportSnapshot heavy = new PassportSnapshot(
                "TIBEB-2026-000004",
                ("የጥበብ" + emojiSurrogates).repeat(15),
                ("አበበ" + emojiSurrogates).repeat(15),
                "ላሊበላ".repeat(12),
                "አማራ",
                ("ጎንደር" + emojiSurrogates).repeat(12),
                "አማራ",
                ("ባህላዊ" + emojiSurrogates).repeat(12),
                ("ጥጥእናሐር" + emojiSurrogates).repeat(16),
                (geezWord + emojiSurrogates + "heritage ").repeat(60)
        );
        String bounded = formatter.format(heavy);
        byte[] utf8 = bounded.getBytes(StandardCharsets.UTF_8);
        assertTrue(utf8.length <= DigitalIdentity.MAX_QR_PAYLOAD_BYTES,
                "Payload UTF-8 byte length must be <= 850, got " + utf8.length);
        assertEquals(9, bounded.split("\n", -1).length);
        // Verify no dangling UTF-16 surrogates and exact UTF-8 roundtrip
        for (int i = 0; i < bounded.length(); i++) {
            char c = bounded.charAt(i);
            if (Character.isHighSurrogate(c)) {
                assertTrue(i + 1 < bounded.length() && Character.isLowSurrogate(bounded.charAt(i + 1)));
                i++;
            } else {
                assertFalse(Character.isLowSurrogate(c));
            }
        }
        String decodedUtf8 = new String(utf8, StandardCharsets.UTF_8);
        assertEquals(bounded, decodedUtf8);

        String[] cappedLines = bounded.split("\n", -1);
        assertTrue(cappedLines[2].substring("Product: ".length()).getBytes(StandardCharsets.UTF_8).length
                <= OfflinePassportQrFormatter.MAX_PRODUCT_BYTES);
        assertTrue(cappedLines[3].substring("Artisan: ".length()).getBytes(StandardCharsets.UTF_8).length
                <= OfflinePassportQrFormatter.MAX_ARTISAN_BYTES);
        assertTrue(cappedLines[4].substring("Origin: ".length()).getBytes(StandardCharsets.UTF_8).length
                <= OfflinePassportQrFormatter.MAX_ORIGIN_BYTES);
        assertTrue(cappedLines[5].substring("Craft Category: ".length()).getBytes(StandardCharsets.UTF_8).length
                <= OfflinePassportQrFormatter.MAX_CATEGORY_BYTES);
        assertTrue(cappedLines[6].substring("Materials: ".length()).getBytes(StandardCharsets.UTF_8).length
                <= OfflinePassportQrFormatter.MAX_MATERIALS_BYTES);
        assertTrue(cappedLines[7].contains("... [Full story in TIBEB Desktop: TIBEB-2026-000004]"));

        // 4. Spaceless Ge'ez + surrogate-pair story truncates cleanly at codepoint/surrogate boundaries (<= 850 B)
        PassportSnapshot spacelessStory = new PassportSnapshot(
                "TIBEB-2026-000005", "Shamma", "Aster Kebede", "", "Amhara",
                "Gondar", "Amhara", "Traditional Weaving", "Cotton",
                ("የጥበብ" + emojiSurrogates).repeat(120)
        );
        String spacelessFormatted = formatter.format(spacelessStory);
        byte[] spacelessUtf8 = spacelessFormatted.getBytes(StandardCharsets.UTF_8);
        assertTrue(spacelessUtf8.length <= DigitalIdentity.MAX_QR_PAYLOAD_BYTES);
        assertEquals(spacelessFormatted, new String(spacelessUtf8, StandardCharsets.UTF_8));
        for (int i = 0; i < spacelessFormatted.length(); i++) {
            char c = spacelessFormatted.charAt(i);
            if (Character.isHighSurrogate(c)) {
                assertTrue(i + 1 < spacelessFormatted.length() && Character.isLowSurrogate(spacelessFormatted.charAt(i + 1)));
                i++;
            } else {
                assertFalse(Character.isLowSurrogate(c));
            }
        }

        // 5. Raw oversized passportCode exceeds MAX_PASSPORT_CODE_BYTES -> rejected cleanly
        PassportSnapshot hugeCode = new PassportSnapshot(
                "TIBEB-" + "9".repeat(50), "Shamma", "Aster Kebede", "", "Amhara",
                "Gondar", "Amhara", "Traditional Weaving", "Cotton", "Short story"
        );
        assertThrows(ValidationException.class, () -> formatter.format(hugeCode));
    }

    @Test
    void identityLifecycleStoryTieBreakFallbackStalenessAndZxingRoundTrip() throws Exception {
        try (Env env = openAuthenticatedEnv("qr-service-full")) {
            CraftCategory weaving = env.categoryDao().findByName("Traditional Weaving").orElseThrow();
            CraftOrigin origin = env.originDao().insert(new CraftOrigin(
                    null, "Gondar Loom Guild", "Amhara", weaving.getId(), weaving.getName(),
                    "Initial Gondar cultural background narrative.", "Two-treadle pit loom", ArchivalStatus.ACTIVE,
                    null, null));
            Artisan artisan = env.artisanDao().insert(new Artisan(
                    null, "ART-2026-0001", "Mekdes Alemu", "Amhara", "Gondar",
                    "Cotton Shamma", 18, "Master weaver", "+251-911-000001", ArchivalStatus.ACTIVE, null, null));

            Product activeProduct = env.productDao().insert(new Product(
                    null, "SKU-2026-0001", "Gondar Royal Shamma", artisan.getId(), origin.getId(),
                    "Hand-spun cotton", "Ceremonial shawl", MoneySantim.parseEtb("3200.00"),
                    ProductStatus.ACTIVE, null, null));
            Product unavailableProduct = env.productDao().insert(new Product(
                    null, "SKU-2026-0002", "Draft Scarf", artisan.getId(), origin.getId(),
                    "Cotton", "Seasonal scarf", MoneySantim.parseEtb("900.00"),
                    ProductStatus.UNAVAILABLE, null, null));
            Product archivedProduct = env.productDao().insert(new Product(
                    null, "SKU-2026-0003", "Retired Cloth", artisan.getId(), origin.getId(),
                    "Cotton", "Retired item", MoneySantim.parseEtb("1200.00"),
                    ProductStatus.ARCHIVED, null, null));

            // Positive-ID & missing-identity validations on DigitalIdentityService & QrCodeService
            assertThrows(ValidationException.class, () -> env.identityService().issuePassport(0L));
            assertThrows(ValidationException.class, () -> env.identityService().isSnapshotStale(-1L));
            assertThrows(ValidationException.class, () -> env.identityService().refreshPassportSnapshot(0L));
            assertThrows(ValidationException.class, () -> env.identityService().revokePassport(0L));
            assertThrows(ValidationException.class, () -> env.identityService().reactivatePassport(0L));
            assertThrows(ValidationException.class, () -> env.identityService().findByProductId(0L));
            assertThrows(ValidationException.class, () -> env.identityService().isSnapshotStale(unavailableProduct.getId()));
            assertThrows(ValidationException.class, () -> env.qrCodeService().renderQrImage(unavailableProduct.getId(), 300));

            // Issuance restricted strictly to ACTIVE products
            assertThrows(ValidationException.class, () -> env.identityService().issuePassport(unavailableProduct.getId()));
            assertThrows(ValidationException.class, () -> env.identityService().issuePassport(archivedProduct.getId()));

            // Issue initial passport with NO stories -> uses cultural_background fallback
            DigitalIdentity issued = env.identityService().issuePassport(activeProduct.getId());
            assertTrue(issued.getPassportCode().matches("TIBEB-\\d{4}-\\d{6}"));
            assertTrue(issued.getQrPayload().contains("Story: Initial Gondar cultural background narrative."));
            assertFalse(env.identityService().isSnapshotStale(activeProduct.getId()));

            // Duplicate issuance blocked
            assertThrows(DuplicateOrConflictException.class,
                    () -> env.identityService().issuePassport(activeProduct.getId()));

            // Editing cultural_background when it IS the active fallback marks snapshot stale
            origin.setCulturalBackground("Updated Gondar cultural heritage text.");
            env.originDao().update(origin);
            assertTrue(env.identityService().isSnapshotStale(activeProduct.getId()));
            env.identityService().refreshPassportSnapshot(activeProduct.getId());
            assertFalse(env.identityService().isSnapshotStale(activeProduct.getId()));

            // Embedded fields (product name/materials/origin_id, artisan name/town, category name) MUST mark stale
            activeProduct.setName("Gondar Royal Shamma Edition 2");
            env.productDao().update(activeProduct);
            assertTrue(env.identityService().isSnapshotStale(activeProduct.getId()));
            env.identityService().refreshPassportSnapshot(activeProduct.getId());

            activeProduct.setMaterials("Organic highland cotton");
            env.productDao().update(activeProduct);
            assertTrue(env.identityService().isSnapshotStale(activeProduct.getId()));
            env.identityService().refreshPassportSnapshot(activeProduct.getId());

            artisan.setTownOrCommunity("Axum");
            artisan.setFullName("Mekdes Alemu II");
            env.artisanDao().update(artisan);
            assertTrue(env.identityService().isSnapshotStale(activeProduct.getId()));
            env.identityService().refreshPassportSnapshot(activeProduct.getId());

            CraftOrigin altOrigin = env.originDao().insert(new CraftOrigin(
                    null, "Axum Loom Guild", "Tigray", weaving.getId(), weaving.getName(),
                    "Axum background", "Loom", ArchivalStatus.ACTIVE, null, null));
            activeProduct.setOriginId(altOrigin.getId());
            env.productDao().update(activeProduct);
            assertTrue(env.identityService().isSnapshotStale(activeProduct.getId()));
            env.identityService().refreshPassportSnapshot(activeProduct.getId());

            weaving.setName("Ethiopian Traditional Weaving");
            env.categoryDao().update(weaving);
            assertTrue(env.identityService().isSnapshotStale(activeProduct.getId()));
            env.identityService().refreshPassportSnapshot(activeProduct.getId());

            // Restore original origin/category/artisan/product labels for subsequent assertions
            weaving.setName("Traditional Weaving");
            env.categoryDao().update(weaving);
            activeProduct.setOriginId(origin.getId());
            env.productDao().update(activeProduct);
            artisan.setFullName("Mekdes Alemu");
            artisan.setTownOrCommunity("Gondar");
            env.artisanDao().update(artisan);
            env.identityService().refreshPassportSnapshot(activeProduct.getId());
            assertFalse(env.identityService().isSnapshotStale(activeProduct.getId()));

            // Non-embedded fields MUST NOT trigger false staleness
            activeProduct.setUnitPrice(MoneySantim.parseEtb("3800.00"));
            activeProduct.setDescription("Updated private description");
            env.productDao().update(activeProduct);
            artisan.setContactInfo("+251-911-999999");
            env.artisanDao().update(artisan);
            assertFalse(env.identityService().isSnapshotStale(activeProduct.getId()));

            // Adding artisan general story overrides cultural_background -> marks stale
            ArtisanStory genStory = env.storyDao().insert(new ArtisanStory(
                    null, artisan.getId(), null, "Artisan General Story",
                    StoryType.BACKGROUND, "General weaving journey in Gondar.", null, null));
            assertTrue(env.identityService().isSnapshotStale(activeProduct.getId()));
            DigitalIdentity refreshedGen = env.identityService().refreshPassportSnapshot(activeProduct.getId());
            assertTrue(refreshedGen.getQrPayload().contains("Story: General weaving journey in Gondar."));

            // Changing cultural_background while shadowed by a story MUST NOT mark stale!
            origin.setCulturalBackground("Shadowed cultural background edit.");
            env.originDao().update(origin);
            assertFalse(env.identityService().isSnapshotStale(activeProduct.getId()));

            // Adding product-linked stories + testing updated_at DESC, id DESC tie-breaker
            ArtisanStory prodStory1 = env.storyDao().insert(new ArtisanStory(
                    null, artisan.getId(), activeProduct.getId(), "Product Story 1",
                    StoryType.TECHNIQUE, "First loom story.", null, null));
            ArtisanStory prodStory2 = env.storyDao().insert(new ArtisanStory(
                    null, artisan.getId(), activeProduct.getId(), "Product Story 2",
                    StoryType.HERITAGE, "የጥበብ ታሪክ በጎንደር ከተማ በእጅ የተሸመነ ልብስ።", null, null));

            // Force identical updated_at on both product stories so id DESC selects prodStory2 deterministically
            String sameTs = "2026-12-04T12:00:00Z";
            env.tx().inWriteTransactionVoid(conn -> {
                try (PreparedStatement ps = conn.prepareStatement("UPDATE artisan_stories SET updated_at = ?")) {
                    ps.setString(1, sameTs);
                    ps.executeUpdate();
                }
            });

            DigitalIdentity refreshedGeez = env.identityService().refreshPassportSnapshot(activeProduct.getId());
            assertTrue(refreshedGeez.getQrPayload().contains("Story: የጥበብ ታሪክ በጎንደር ከተማ"));
            assertFalse(env.identityService().isSnapshotStale(activeProduct.getId()));

            // Modifying shadowed older story does NOT mark stale
            prodStory1.setNarrative("Edited older shadowed product story.");
            env.storyDao().update(prodStory1);
            env.tx().inWriteTransactionVoid(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE artisan_stories SET updated_at = ? WHERE id = ?")) {
                    ps.setString(1, "2026-12-04T11:00:00Z");
                    ps.setLong(2, prodStory1.getId());
                    ps.executeUpdate();
                }
            });
            assertFalse(env.identityService().isSnapshotStale(activeProduct.getId()));

            // ZXing PNG export & UTF-8 round-trip decode for ACTIVE passport
            Path pngOut = tempDir.resolve("qr-exports/gondar-shamma.png");
            BufferedImage preview = env.qrCodeService().renderQrImage(activeProduct.getId(), QrCodeService.DEFAULT_QR_SIZE_PX);
            assertNotNull(preview);
            env.qrCodeService().exportQrPng(activeProduct.getId(), pngOut, 400);
            assertTrue(Files.isRegularFile(pngOut));

            BufferedImage readBackImg = ImageIO.read(pngOut.toFile());
            BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(readBackImg)));
            Map<DecodeHintType, Object> decodeHints = new EnumMap<>(DecodeHintType.class);
            decodeHints.put(DecodeHintType.CHARACTER_SET, StandardCharsets.UTF_8.name());
            Result decoded = new QRCodeReader().decode(bitmap, decodeHints);
            assertEquals(refreshedGeez.getQrPayload(), decoded.getText());

            // Also test ZXing PNG export + round-trip decode on a max-850-byte truncated Ge'ez payload
            prodStory2.setNarrative("የኢትዮጵያ የእጅ ጥበብ ታሪክ በጎንደር ከተማ በባህላዊ የሽመና ሙያ ".repeat(25));
            env.storyDao().update(prodStory2);
            DigitalIdentity max850Geez = env.identityService().refreshPassportSnapshot(activeProduct.getId());
            int max850Bytes = max850Geez.getQrPayload().getBytes(StandardCharsets.UTF_8).length;
            assertTrue(max850Bytes <= DigitalIdentity.MAX_QR_PAYLOAD_BYTES && max850Bytes > 700);
            Path maxPngOut = tempDir.resolve("qr-exports/gondar-shamma-max850.png");
            env.qrCodeService().exportQrPng(activeProduct.getId(), maxPngOut, 480);
            BufferedImage maxImg = ImageIO.read(maxPngOut.toFile());
            BinaryBitmap maxBitmap = new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(maxImg)));
            Result maxDecoded = new QRCodeReader().decode(maxBitmap, decodeHints);
            assertEquals(max850Geez.getQrPayload(), maxDecoded.getText());

            // Deleting selected story shifts selector cleanly & marks snapshot stale
            env.storyDao().deleteById(prodStory2.getId());
            assertTrue(env.identityService().isSnapshotStale(activeProduct.getId()));
            DigitalIdentity shifted = env.identityService().refreshPassportSnapshot(activeProduct.getId());
            assertTrue(shifted.getQrPayload().contains("Story: Edited older shadowed product story."));

            // Delete remaining stories -> falls back to shadowed cultural_background!
            env.storyDao().deleteById(prodStory1.getId());
            env.storyDao().deleteById(genStory.getId());
            DigitalIdentity backToCulture = env.identityService().refreshPassportSnapshot(activeProduct.getId());
            assertTrue(backToCulture.getQrPayload().contains("Story: Shadowed cultural background edit."));

            // Revoked passport blocks QR render & PNG export, and cannot reactivate while product ARCHIVED
            env.identityService().revokePassport(activeProduct.getId());
            assertThrows(ValidationException.class, () -> env.qrCodeService().renderQrImage(activeProduct.getId(), 300));
            assertThrows(ValidationException.class,
                    () -> env.qrCodeService().exportQrPng(activeProduct.getId(), tempDir.resolve("revoked.png"), 300));

            env.productDao().updateStatus(activeProduct.getId(), ProductStatus.ARCHIVED);
            assertThrows(DuplicateOrConflictException.class,
                    () -> env.identityService().reactivatePassport(activeProduct.getId()));

            // Unarchive product to ACTIVE -> reactivatePassport succeeds and re-enables QR export
            env.productDao().updateStatus(activeProduct.getId(), ProductStatus.ACTIVE);
            DigitalIdentity reactivated = env.identityService().reactivatePassport(activeProduct.getId());
            assertEquals(IdentityStatus.ACTIVE, reactivated.getStatus());
            Path reactivatedPng = tempDir.resolve("qr-exports/reactivated.png");
            env.qrCodeService().exportQrPng(activeProduct.getId(), reactivatedPng, 360);
            assertTrue(Files.isRegularFile(reactivatedPng));
            // QrCodeService invalid sizes, null destination, and directory-as-file errors on ACTIVE identity
            assertThrows(ValidationException.class, () -> env.qrCodeService().renderQrImage(activeProduct.getId(), 63));
            assertThrows(ValidationException.class, () -> env.qrCodeService().renderQrImage(activeProduct.getId(), 2049));
            assertThrows(ValidationException.class, () -> env.qrCodeService().exportQrPng(activeProduct.getId(), null, 360));
            assertThrows(PersistenceException.class, () -> env.qrCodeService().exportQrPng(activeProduct.getId(), tempDir, 360));
            env.identityService().revokePassport(activeProduct.getId());

            // Visitor mode succeeds on all read-only #7 lookups & #8 filtered searches even with REVOKED status,
            // while admin QR/identity operations reject Visitor Mode
            env.authService().logout();
            ProductPassportView visitorView = env.storyAccessService()
                    .findByPassportCode(backToCulture.getPassportCode()).orElseThrow();
            assertEquals(IdentityStatus.REVOKED, visitorView.digitalIdentity().getStatus());
            assertEquals(activeProduct.getId(),
                    env.storyAccessService().findByProductSku("sku-2026-0001").orElseThrow().product().getId());
            assertEquals(activeProduct.getId(),
                    env.storyAccessService().findByProductId(activeProduct.getId()).orElseThrow().product().getId());
            assertTrue(env.storyAccessService().findByPassportCode("  ").isEmpty());
            assertTrue(env.storyAccessService().findByProductSku("NON-EXISTENT").isEmpty());

            // Filtered CatalogueService search (#8) & helper lookup methods
            assertFalse(env.catalogueService().listActiveCategories().isEmpty());
            assertFalse(env.catalogueService().listSelectableOrigins().isEmpty());
            assertFalse(env.catalogueService().listActiveArtisans().isEmpty());
            assertFalse(env.catalogueService().search(CatalogueFilter.empty()).isEmpty());
            assertEquals(1, env.catalogueService().search(new CatalogueFilter(
                    "Edition 2", weaving.getId(), origin.getId(), "Amhara", artisan.getId(), ProductStatus.ACTIVE)).size());
            assertTrue(env.catalogueService().search(new CatalogueFilter(
                    "NoSuchKeyword", null, null, null, null, null)).isEmpty());
            assertThrows(ValidationException.class, () -> env.catalogueService().search(
                    new CatalogueFilter(null, 0L, null, null, null, null)));

            // Complete Visitor Mode AuthorizationException coverage across DigitalIdentityService & QrCodeService
            assertThrows(AuthorizationException.class, () -> env.identityService().issuePassport(activeProduct.getId()));
            assertThrows(AuthorizationException.class, () -> env.identityService().isSnapshotStale(activeProduct.getId()));
            assertThrows(AuthorizationException.class, () -> env.identityService().refreshPassportSnapshot(activeProduct.getId()));
            assertThrows(AuthorizationException.class, () -> env.identityService().revokePassport(activeProduct.getId()));
            assertThrows(AuthorizationException.class, () -> env.identityService().reactivatePassport(activeProduct.getId()));
            assertThrows(AuthorizationException.class, () -> env.identityService().findByProductId(activeProduct.getId()));
            assertThrows(AuthorizationException.class, () -> env.qrCodeService().renderQrImage(activeProduct.getId(), 300));
            assertThrows(AuthorizationException.class,
                    () -> env.qrCodeService().exportQrPng(activeProduct.getId(), tempDir.resolve("denied.png"), 300));
        }
    }

    @Test
    void digitalIdentityDaoPreservesClockIssuedAtTimestamp() throws Exception {
        try (Env env = openAuthenticatedEnv("qr-clock-issued-at")) {
            CraftCategory weaving = env.categoryDao().findByName("Traditional Weaving").orElseThrow();
            CraftOrigin origin = env.originDao().insert(new CraftOrigin(
                    null, "Dorze", "South Ethiopia", weaving.getId(), weaving.getName(),
                    "Highland weave", "Loom", ArchivalStatus.ACTIVE, null, null));
            Artisan artisan = env.artisanDao().insert(new Artisan(
                    null, "ART-2025-0001", "Tadesse Lemma", "South Ethiopia", "Dorze",
                    "Weaving", 15, "Bio", "", ArchivalStatus.ACTIVE, null, null));
            Product product = env.productDao().insert(new Product(
                    null, "SKU-2025-0001", "Dorze Shamma", artisan.getId(), origin.getId(),
                    "Cotton", "", MoneySantim.parseEtb("2100.00"), ProductStatus.ACTIVE, null, null));

            Instant fixedInstant = Instant.parse("2025-07-15T08:30:00Z");
            Clock fixedClock = Clock.fixed(fixedInstant, ZoneOffset.UTC);
            DigitalIdentityService clockedService = new DigitalIdentityService(
                    env.identityDao(), env.passportQueryDao(), env.productDao(),
                    env.storyDao(), env.formatter(), env.authService(), fixedClock);

            DigitalIdentity issued = clockedService.issuePassport(product.getId());
            assertEquals("TIBEB-2025-000001", issued.getPassportCode());
            assertEquals(fixedInstant, issued.getIssuedAt());

            DigitalIdentity reloaded = env.identityDao().findByProductId(product.getId()).orElseThrow();
            assertEquals(fixedInstant, reloaded.getIssuedAt());
        }
    }
}
