# TIBEB — Phase 2, Step 2: OOP Domain, Application Logic & Desktop GUI Architecture

**Project:** TIBEB – Ethiopian Artisan Digital Identity and Craft Storytelling Platform  
**Document Version:** 1.2 (Final Locked Architecture)  
**Status:** Design Complete & Locked (Awaiting Explicit Phase 3 Authorization)  
**Target Directory:** `C:\Users\Administrator\Desktop\TIBEB`  
**Stack:** Java 24 (`JDK 24.0.2`), Java Swing + FlatLaf `3.8`, SQLite (`sqlite-jdbc 3.54.1.0`), ZXing `3.5.4`

> **Strict Boundary Notice:** This document specifies the OOP class hierarchy, application service contracts, and desktop GUI architecture **before coding**. Zero `.java` source files, `.sql` files, or GUI screens have been created.

---

## 1. Layered Package Architecture & Dependency Direction

```text
com.tibeb.ui          (Swing + FlatLaf views, theme, SwingWorker async bridge)
     │  depends on
     ▼
com.tibeb.service     (Business rules, validation, AuthService guard, transactions, QR/Reports)
     │  depends on
     ▼
com.tibeb.persistence (DatabaseManager, SchemaMigrator, TransactionManager, DAO interfaces & JDBC impls)
     │  depends on
     ▼
com.tibeb.domain      (Pure OOP entities, value objects, enums, domain interfaces, exceptions)

com.tibeb.app         (Bootstrap: Main, AppContext dependency wiring, runtime paths, shutdown hook)
```

- **Strict Layer Isolation:**
  - `com.tibeb.domain` has **zero** imports from `java.sql.*`, `javax.swing.*`, `com.formdev.flatlaf.*`, or `com.google.zxing.*`.
  - `com.tibeb.ui` **never** writes SQL, opens JDBC connections, or bypasses `com.tibeb.service`.
  - Authorization (`AuthService.requireAuthenticatedAdmin()`) is enforced inside `com.tibeb.service`, never only in `com.tibeb.ui`.

---

## 2. OOP Domain Architecture (`com.tibeb.domain`)

### 2.1 Explicit OOP Pillars
1. **Abstraction:**
   - `abstract class BaseEntity` — `Long id`, `Instant createdAt`, `Instant updatedAt`, `public abstract void validate();`.
   - `abstract class Person extends BaseEntity` — shared `fullName`, `contactInfo`, and person validation.
   - `interface Identifiable` — `String getIdentityCode(); String getDisplayLabel();` implemented by `Artisan`, `Product`, and `DigitalIdentity`.
   - `interface Archivable` — `ArchivalStatus getStatus(); boolean isActive();` implemented by `Artisan`, `CraftCategory`, and `CraftOrigin`.
   - `interface ReportGenerator<T>` — `String getReportTitle(); List<String> getColumnHeaders(); ReportTableData generate(ReportFilter filter);`.
   - `interface QrPayloadFormatter` — `String format(PassportSnapshot snapshot);`.
2. **Inheritance:**
   - `Artisan extends Person implements Identifiable, Archivable`
   - `Administrator extends Person`
   - `CraftCategory extends BaseEntity implements Archivable`
   - `CraftOrigin extends BaseEntity implements Archivable`
   - `Product extends BaseEntity implements Identifiable`
   - `ArtisanStory extends BaseEntity`
   - `DigitalIdentity extends BaseEntity implements Identifiable`
   - `SaleRecord extends BaseEntity`
3. **Encapsulation & Financial Overflow Safety (`MoneySantim`):**
   - `MoneySantim` (immutable `final` value object wrapping `long santim`):
     - `MAX_UNIT_PRICE_SANTIM = 10_000_000_000L` (`100,000,000.00 ETB`)
     - `MAX_SALE_QUANTITY = 1_000_000`
     - `MoneySantim.parseEtb(String)` parses via `BigDecimal` (`RoundingMode.UNNECESSARY`, max 2 decimal places) into exact `long santim` within `[0, MAX_UNIT_PRICE_SANTIM]`.
     - `multiply(int quantity)` validates `1 <= quantity <= MAX_SALE_QUANTITY` and uses `Math.multiplyExact`; `add(MoneySantim)` uses `Math.addExact`.
     - `toEtbFormatted()` renders `"1,250.00 ETB"`. Zero `float`/`double` types anywhere in domain/service/persistence.
4. **Polymorphism:**
   - `ReportService` dispatches uniformly across `ReportGenerator<?>` implementations (`RegisteredArtisansReport`, `RegisteredProductsReport`, `CraftCategoriesReport`, `SalesAndEarningsReport`).
   - `OfflinePassportQrFormatter implements QrPayloadFormatter` performs Unicode NFC normalization, whitespace collapsing, codepoint-safe UTF-8 truncation (`<= 850` bytes), and exact 9-line canonical formatting.

### 2.2 Domain Enums & Typed Exceptions
- **Enums:** `ArchivalStatus` (`ACTIVE`, `ARCHIVED`), `ProductStatus` (`ACTIVE`, `UNAVAILABLE`, `ARCHIVED`), `StoryType` (`BACKGROUND`, `TECHNIQUE`, `HERITAGE`), `IdentityStatus` (`ACTIVE`, `REVOKED`), `DistributionChannel` (`TOURIST`, `MUSEUM`, `EXPORTER`, `LOCAL_SHOP`, `OTHER`), `SaleRecordStatus` (`RECORDED`, `VOIDED`).
- **Exceptions:** `TibebException`, `ValidationException`, `AuthorizationException`, `DuplicateOrConflictException`, `PersistenceException`.

---

## 3. Persistence & Service Contracts (`com.tibeb.persistence` & `com.tibeb.service`)

### 3.1 Persistence Contracts
- **`DatabaseManager` & Coherent JDBC Transaction Strategy:**
  - Configures `SQLiteConfig`:
    - `enforceForeignKeys(true)`
    - `setBusyTimeout(5000)`
    - `setTransactionMode(SQLiteConfig.TransactionMode.IMMEDIATE)`
  - Read queries run with `autoCommit = true`.
  - `TransactionManager.inWriteTransaction(...)` sets `conn.setAutoCommit(false)` (letting `sqlite-jdbc` issue `BEGIN IMMEDIATE` via `TransactionMode.IMMEDIATE`), calls `commit()` on success and `rollback()` on error—never issuing manual `BEGIN IMMEDIATE` on top of `setAutoCommit(false)`.
- **`SchemaMigrator`:**
  - Uses `PRAGMA user_version` (`TARGET_VERSION = 1`).
  - Rejects `user_version > TARGET_VERSION` immediately on startup (never opens unknown future schemas).
  - Seeds standardized `craft_categories` taxonomy only when initializing from `user_version == 0`.
- **`BackupService` (WAL-Safe Backup & Verified Windows Restore):**
  - **Backup:** Executes `PRAGMA wal_checkpoint(TRUNCATE);` and checks returned `busy == 0` (retries briefly; fails cleanly if still busy), runs `VACUUM INTO '<temp-backup>'`, validates the generated backup read-only (`PRAGMA integrity_check;` = `ok`, matching source database's current `user_version` in `1..TARGET_VERSION`, 8 core tables present), then atomically moves it to the target path.
  - **Restore:** Validates candidate file read-only (`integrity_check = ok`, `1 <= user_version <= TARGET_VERSION`, 8 tables present; rejects unsupported future versions) -> acquires exclusive maintenance lock, snapshots live DB, closes all JDBC connections -> deletes stale `-wal` and `-shm` files -> replaces `tibeb.db` via same-volume staging (`tibeb.db.prev.tmp` + `tibeb.db.restore.tmp`) with automatic recovery on failed/interrupted replacement -> reopens, verifies integrity, runs forward migrations if needed, and revalidates Admin session.
- **DAOs:** `ArtisanDao`, `CraftCategoryDao`, `CraftOriginDao`, `ProductDao`, `ArtisanStoryDao`, `DigitalIdentityDao`, `SaleRecordDao`, `AdministratorDao`, `CatalogueQueryDao`, `PassportQueryDao`, `ReportQueryDao`.

### 3.2 Application Services & Service-Layer Authorization
- **`AuthService`:**
  - First-run setup when `administrators` has 0 rows (no hardcoded credentials).
  - `PasswordPolicy`: minimum **12 characters** (max 128), common/weak password denylist, rejects username/full-name reuse, zero character-combination formulas.
  - `PasswordHasher`: salted `PBKDF2WithHmacSHA256` (16-byte `SecureRandom` salt, per-row iteration encoding, constant-time `MessageDigest.isEqual`, `char[]` buffer zeroing). Phase 3/4 benchmarking will test `600,000` (OWASP baseline) against `310,000` and `210,000` iterations on JDK `24.0.2` before locking the default iteration constant.
  - Lockout: `5` consecutive failed login attempts trigger a persistent `15`-minute cooldown (`failed_login_attempts`, `locked_until`).
  - `requireAuthenticatedAdmin()` invoked at entry of all write/QR-issuance/sales/void/backup/admin-report service methods.
- **Visitor-Accessible Read-Only Services (`#7` & `#8`):** `CatalogueService`, `ProductStoryAccessService`.
- **Admin-Only Services (`#1`–`#6`, `#9`, `#10`):**
  - `ArtisanService`, `CraftCategoryService`, `CraftOriginService` (blocks reactivating an `ARCHIVED` origin while its parent category is `ARCHIVED`), `ProductService` (enforces active artisan, active origin, active origin craft category, and locks `artisan_id` once `sales_records` or product-linked `artisan_stories` exist — Option A), `ArtisanStoryService`, `DigitalIdentityService` (blocks reactivating `REVOKED` identity while product is `ARCHIVED`), `QrCodeService` (ZXing `3.5.4` + canonical UTF-8 payload `<= 850` B + payload-only SHA-256 staleness check), `SalesService` (enforces `ACTIVE` product + append-only voiding), `ReportService`, `BackupService`.

### 3.3 Owner-Approved Phase 4 Errata & Bounded Extensions (2026-12-04)
*(Historical Phase 2 text in §§1–3.2 is preserved verbatim above for audit traceability; the following project-owner approvals formally supersede the specific clauses noted below without altering any other locked Phase 2 or Phase 3 rule.)*

1. **Password-Policy Erratum (Superseding §3.2):** By explicit project-owner approval recorded in `docs/PHASE_4_IMPLEMENTATION_PLAN.md` (`v2.1`) and `docs/DEVELOPMENT_LOG.md`, `PasswordPolicy` enforces:
   - Minimum **12 characters** with **no additional maximum length requirement** (superseding `(max 128)` in §3.2).
   - **No** mandatory character-class combination formula and **no** uniform-character rejection rule.
   - **No** full-name reuse rejection rule (superseding `full-name reuse` in §3.2).
   - Rejects **blank/empty/whitespace passwords**, **common and weak passwords** (denylist), and **username reuse** (case-insensitive check).
   - All `PasswordHasher` (`PBKDF2WithHmacSHA256`, random 16-byte salt, 256-bit derived key, constant-time verification, `char[]` buffer clearing) and persistent 5-failure / 15-minute lockout requirements remain intact.
2. **Bounded Persistence Extension (`AdministratorDao.insertFirstIfEmpty`):** To support database-atomic first-administrator setup without placing SQL in `com.tibeb.service` or nesting separate connections inside `TransactionManager`, the project owner explicitly authorized adding `AdministratorDao.insertFirstIfEmpty(Administrator)` (implemented in `SqliteAdministratorDao` inside a single `TransactionManager.inWriteTransaction` connection) as a bounded Phase 4 persistence extension. All existing DAO interfaces, methods, and schema triggers remain unchanged.
3. **Phase 4 Contract Package Placement (`com.tibeb.service`):** Because `com.tibeb.domain` was locked with 32 files in Phase 3, `ReportGenerator<T>`, `ReportFilter`, `ReportTableData`, `QrPayloadFormatter`, and `PassportSnapshot` (listed conceptually in §2.1 before Phase 3 split) are placed in `com.tibeb.service` during Phase 4 so zero Phase 3 files are altered.

---

## 4. Desktop GUI Architecture (`com.tibeb.ui`)

### 4.1 Visual Direction (`TibebTheme`)
- **Palette:** Forest Green (`#1B4332`), Deep Moss (`#2D6A4F`), Heritage Gold (`#C9A227`), Soft Gold Highlight (`#F3E7C3`), Ivory Canvas (`#FAF7F0`), Warm Parchment (`#F2ECE0`), Charcoal Ink (`#1F2421`), Muted Slate (`#5C645E`), Alert Crimson (`#9B2226`).
- **Ethiopian Geometric Accent:** `TibebPatternBanner` (`Graphics2D` traditional woven diamond trim) for visual framing only.
- **FlatLaf `3.8`:** Consistent typography, spacing, and rounded card hierarchy; compatible with JDK 24 (`--enable-native-access=ALL-UNNAMED` or `flatlaf.useNativeLibrary=false`).

### 4.2 Main Shell, Mode Switching & 10-Functionality Navigation
- **Header:** TIBEB brand, Mode Pill (`Visitor Mode (Read-Only)` vs. `Administrator: <Full Name>`), **`Admin Sign In`** / **`Return to Visitor Mode`**.
- **Public / Discovery Views (Always Visible):**
  1. `Product Catalogue & Search` (`#8`)
  2. `Product Story Access` (`#7`)
- **Administration Views (Visible in Admin Mode; Service-Enforced):**
  3. `Artisan Management` (`#1`)
  4. `Craft Origins & Categories` (`#3`)
  5. `Product Management` (`#2`)
  6. `Artisan Stories` (`#4`)
  7. `Digital Identity & QR Codes` (`#5`, `#6` — live QR preview, staleness badge when embedded fields or selected story change/are deleted, refresh QR, export PNG)
  8. `Sales & Product Records` (`#9` — `ACTIVE` products only, append-only ledger with `All | Recorded | Voided` filter and Void dialog)
  9. `Admin & Reports` (`#10` — 4 polymorphic reports incl. voided audit data, CSV export, Admin Account Manager, WAL Backup Export & Verified Restore)

### 4.3 Async Execution & Error Handling
- `AsyncTaskRunner` (`SwingWorker` wrapper) keeps all DB/QR/Backup I/O off the EDT.
- `UiErrorHandler` logs unexpected exceptions via SLF4J/Logback to `%LOCALAPPDATA%\TIBEB\logs\` and presents explicit user-facing dialogs (never silent failures).
