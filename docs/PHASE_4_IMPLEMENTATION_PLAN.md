# TIBEB — Phase 4 Implementation Plan (Application Services)

**Project:** TIBEB – Ethiopian Artisan Digital Identity and Craft Storytelling Platform  
**Document Version:** 2.1 (Remediated Pre-Implementation Plan)  
**Status:** Blocker Remediation Complete (Awaiting Independent Audit & Explicit Phase 4 Implementation Authorization)  
**Target Directory:** `C:\Users\Administrator\Desktop\TIBEB`  
**Phase Scope:** `com.tibeb.service` (services, QR formatter/contracts, report generators/contracts, sanitized `AdminSummary`), bounded Phase 4 persistence addition `AdministratorDao.insertFirstIfEmpty(Administrator)` (interface + `SqliteAdministratorDao`), and `src/test/java/com/tibeb/service/`  
**Hard Boundaries:** Zero Swing/FlatLaf UI classes, zero Phase 5 work, zero networking/web/API QR endpoints, zero database schema modifications, zero changes to existing Phase 3 `com.tibeb.domain` files, zero edits to existing DAO signatures/implementations beyond the explicitly authorized `AdministratorDao.insertFirstIfEmpty(Administrator)` extension, and zero unapproved changes to locked Phase 2 architecture (`v3.2`/`v1.2`).

---

## 1. Inspected Phase 2 & Phase 3 Baseline Inventory

### Phase 2 Specifications & Approved Amendments Inspected
- `docs/PHASE_2_DATABASE_ARCHITECTURE.md` (`v3.2`, locked)
- `docs/PHASE_2_OOP_AND_GUI_ARCHITECTURE.md` (`v1.2`, locked + `§3.3` Owner-Approved Phase 4 Errata & Bounded Extensions)
- `docs/ARCHITECTURE_AND_DECISIONS.md` (locked + `§3` Owner-Approved Phase 4 Amendments & Bounded Extensions)
- `docs/DEVELOPMENT_LOG.md`

### Existing Phase 3 Components Inspected (Unchanged Baseline)
- **Domain Core (`com.tibeb.domain` — 32 files, locked):**
  - Exceptions: `TibebException`, `ValidationException`, `AuthorizationException`, `DuplicateOrConflictException`, `PersistenceException`.
  - Enums & Contracts: `ArchivalStatus`, `ProductStatus`, `StoryType`, `IdentityStatus`, `DistributionChannel`, `SaleRecordStatus`, `BaseEntity`, `Person`, `Identifiable`, `Archivable`, `MoneySantim`.
  - Entities: `Artisan`, `CraftCategory`, `CraftOrigin`, `Product`, `ArtisanStory`, `DigitalIdentity`, `SaleRecord`, `Administrator`.
  - Query Projections: `CatalogueFilter`, `CatalogueItemView`, `ProductPassportView`, `SaleLedgerView`, `SalesAuditSummary`, `ArtisanReportRow`, `ProductReportRow`, `CategoryReportRow`.
- **Persistence Layer (`com.tibeb.persistence` — 29 files):**
  - Infrastructure: `DatabaseManager`, `TransactionManager`, `SchemaMigrator`, `BackupManager`, `SqlScriptSplitter`, `JdbcSupport`.
  - DAO Interfaces & SQLite Implementations (`Dao<T, ID>` + `11` pairs): `ArtisanDao`, `CraftCategoryDao`, `CraftOriginDao`, `ProductDao`, `ArtisanStoryDao`, `DigitalIdentityDao`, `SaleRecordDao`, `AdministratorDao`, `CatalogueQueryDao`, `PassportQueryDao`, `ReportQueryDao`.
- **Build & Test Baseline:** `mvn clean test` on Oracle JDK `24.0.2` passes `18/18` tests (`0` failures, `0` errors, `0` skipped) under `--enable-native-access=ALL-UNNAMED --illegal-native-access=deny`.

### Approved Exceptions to Locked Phase 2/3 Baseline (Owner-Authorized)
1. **Password-Policy Erratum (Superseding Phase 2 `v1.2 §3.2` wording, historical trace preserved in `v1.2 §3.3` and `ARCHITECTURE_AND_DECISIONS.md §3`):** Removes maximum length cap (`max 128`) and full-name reuse rejection; rejects blank/whitespace-only passwords, common/weak passwords, and username reuse while enforcing minimum `12` characters and preserving all PBKDF2 / lockout guarantees.
2. **Bounded Phase 4 DAO Extension (`AdministratorDao.insertFirstIfEmpty(Administrator)`):** Authorized for Phase 4 implementation inside `AdministratorDao` + `SqliteAdministratorDao` so `AuthService.createFirstAdministrator` executes atomically in a single `TransactionManager.inWriteTransaction` connection without putting SQL in `com.tibeb.service` or nesting separate connections.
3. **Contract Package Placement (`com.tibeb.service`):** `ReportGenerator<T>`, `ReportFilter`, `ReportTableData`, `QrPayloadFormatter`, `PassportSnapshot`, and `AdminSummary` reside in `com.tibeb.service` (keeping Phase 3 `com.tibeb.domain` unmodified while keeping pure domain contracts free of Swing/ZXing/`java.sql.*` dependencies).

---

## 2. Service-to-Persistence Dependency Map

| Service / Contract (`com.tibeb.service`) | Functionalities | Persistence / Domain Dependencies | Auth Guard & Access Rules |
| :--- | :--- | :--- | :--- |
| `AuthService` (+ `PasswordPolicy`, `PasswordHasher`, `AdminSummary`) | `#10` | `AdministratorDao` (incl. `insertFirstIfEmpty`) | **Public:** `hasAnyAdministrator()`, `createFirstAdministrator()`, `login()`, `logout()`, `getCurrentAdmin()` (returns sanitized `Optional<AdminSummary>`). **Internal Session Hook (called by `BackupService`):** `revalidateCurrentSessionAfterRestore()` (unauthenticated-safe; does **not** require active session). **Admin Required:** `listAdministrators()` (sanitized `List<AdminSummary>`), `createAdministrator()`, `updateAdminProfile()`, `setAdminActive()`, `changePassword()`. |
| `ArtisanService` | `#1` | `ArtisanDao`, `AuthService` | **Admin Required** (`requireAuthenticatedAdmin()`) for register, update, archive, reactivate, delete, duplicate hint lookup, code suggestion. |
| `CraftCategoryService` | `#3`, `#10` | `CraftCategoryDao`, `AuthService` | **Admin Required** for add, rename/update, archive, reactivate. |
| `CraftOriginService` | `#3` | `CraftOriginDao`, `CraftCategoryDao`, `AuthService` | **Admin Required** for create, update, archive, reactivate, delete. |
| `ProductService` | `#2` | `ProductDao`, `ArtisanDao`, `CraftOriginDao`, `CraftCategoryDao`, `AuthService` | **Admin Required** for register, update, updateStatus, delete, SKU suggestion. |
| `ArtisanStoryService` | `#4` | `ArtisanStoryDao`, `ArtisanDao`, `ProductDao`, `AuthService` | **Admin Required** for create, update, delete. |
| `DigitalIdentityService` | `#5` | `DigitalIdentityDao`, `PassportQueryDao`, `ProductDao`, `ArtisanStoryDao`, `QrPayloadFormatter`, `AuthService` | **Admin Required** for `issuePassport` (`ACTIVE` products only), `refreshPassportSnapshot`, `revokePassport`, `reactivatePassport`, `isSnapshotStale`, `findByProductId`. |
| `QrCodeService` | `#6` | `DigitalIdentityService`, ZXing `QRCodeWriter`/`MatrixToImageWriter`, `AuthService` | **Admin Required** for rendering live QR `BufferedImage` previews and exporting PNG labels (`IdentityStatus.ACTIVE` passports only; rejects `REVOKED`). |
| `ProductStoryAccessService` | `#7` | `PassportQueryDao` | **Visitor & Admin (Read-Only)** — no admin auth required; exposes public passport story view. |
| `CatalogueService` | `#8` | `CatalogueQueryDao`, `CraftCategoryDao`, `CraftOriginDao`, `ArtisanDao` | **Visitor & Admin (Read-Only)** — no admin auth required. |
| `SalesService` | `#9` | `SaleRecordDao`, `ProductDao`, `AuthService` | **Admin Required** for `recordSale`, `voidSale`, `findLedgerViews`, reference suggestion. |
| `ReportService` (+ `ReportGenerator<T>`, `ReportFilter`, `ReportTableData`, `4` generators, `CsvReportExporter`) | `#10` | `ReportQueryDao`, `SaleRecordDao`, `AuthService` | **Admin Required** for generating reports & exporting CSV. |
| `BackupService` | `#10` | `BackupManager`, `AuthService` | **Admin Required** (`requireAuthenticatedAdmin()`) at entry of `createBackup` & `restoreBackup` **before** backup/restore begins; invokes `authService.revalidateCurrentSessionAfterRestore()` after successful restore. |

---

## 3. Detailed Service Contracts, Validation & Transaction Boundaries

### 3.1 `AuthService`, `PasswordPolicy`, `PasswordHasher` & Bounded DAO Extension
- **Password Policy (`PasswordPolicy` — Superseding Phase 2 `v1.2 §3.2` via Owner Erratum):**
  - Accepts `char[]` (never logs raw passwords).
  - Enforces **minimum 12 characters**, with **no additional maximum length requirement**.
  - **No** mandatory uppercase/lowercase/digit/special-character combination formula.
  - **No** uniform-character rejection rule and **no** full-name reuse rejection rule.
  - Rejects **empty/blank/whitespace-only passwords** (`isBlank()` after checking characters), **common and weak passwords** (denylist), and **username reuse** (case-insensitive comparison against trimmed `username`).
- **Password Hashing (`PasswordHasher`):**
  - `PBKDF2WithHmacSHA256`, 16-byte `SecureRandom` salt, **256-bit derived key**, encoded per-row as `pbkdf2_sha256$<iterations>$<salt_b64>$<hash_b64>`.
  - Constant-time `MessageDigest.isEqual(...)`; clears `PBEKeySpec.clearPassword()` and source `char[]` arrays via `Arrays.fill(..., '\0')` inside `finally` on both normal and error/rejection paths.
  - Safely rejects malformed stored `password_hash` formats without crashing or throwing unhandled parsing errors during verification.
- **Authorized Bounded DAO Extension & Atomic First-Administrator Creation (`#10`):**
  - **Planned DAO Addition (Phase 4 Persistence Extension Only — Do Not Implement Until Phase 4 Is Authorized):**
    - Interface `AdministratorDao`: add `Administrator insertFirstIfEmpty(Administrator administrator);`
    - Implementation `SqliteAdministratorDao.insertFirstIfEmpty(Administrator administrator)`:
      1. Validates `administrator != null` and invokes `administrator.validate()`.
      2. Executes inside **exactly one** `tx.inWriteTransaction(conn -> ...)` call (single JDBC `Connection` configured with `SQLiteConfig.TransactionMode.IMMEDIATE`, `busyTimeout=5000`, `setAutoCommit(false)`).
      3. Runs `SELECT COUNT(*) FROM administrators` directly on `conn` — **never** calling `countAll()`, `insert()`, or any other DAO method that opens a second `Connection`.
      4. If `count > 0`, throws `DuplicateOrConflictException("Initial administrator already exists.")`, rolling back cleanly and preserving existing rows untouched.
      5. If `count == 0`, stamps UTC `created_at` and `updated_at`, executes `INSERT INTO administrators (...)` on `conn`, retrieves generated primary key via `JdbcSupport.extractGeneratedId(...)`, and returns the persisted `Administrator` with `id` and timestamps.
      6. Preserves all existing `AdministratorDao` methods (`countAll()`, `countActive()`, `insert()`, etc.) and all database constraints (`NOT NULL`, `UNIQUE`, `CHECK` constraints, and triggers).
  - **Service Behavior (`AuthService.createFirstAdministrator`):**
    - Contains **zero SQL**. Validates inputs and `PasswordPolicy`, hashes password (`char[]` wiped in `finally`), constructs `Administrator`, and delegates to `administratorDao.insertFirstIfEmpty(admin)`.
    - **Already Initialized DB Result:** Always fails deterministically with `DuplicateOrConflictException` leaving the DB unmodified.
    - **Concurrency Guarantee:** Concurrent callers serialize at SQLite's `BEGIN IMMEDIATE` write lock; **exactly one winner** observes `COUNT(*) == 0` and commits the single row (`countAll() == 1`), while all concurrent losers observe `COUNT(*) > 0` and receive `DuplicateOrConflictException`.
- **Sanitized Admin Views, Account Management & Password Changes:**
  - `public record AdminSummary(long id, String username, String fullName, boolean active, int failedLoginAttempts, Instant lockedUntil, Instant createdAt, Instant updatedAt)` exposes **no `passwordHash`**.
  - `getCurrentAdmin()` returns `Optional<AdminSummary>`.
  - `listAdministrators()` (`Admin Required`) calls `administratorDao.findAll()` and maps each row to `AdminSummary`.
  - `createAdministrator(...)`, `updateAdminProfile(...)`, `setAdminActive(long adminId, boolean active)`, and `changePassword(char[] currentPassword, char[] newPassword)` all enforce positive `adminId > 0`, `requireAuthenticatedAdmin()`, and `PasswordPolicy`:
    - `setAdminActive(adminId, false)`: if the target admin is currently active and `administratorDao.countActive() <= 1`, rejects deactivating the **last active administrator** (`DuplicateOrConflictException`).
    - `changePassword(...)`: verifies `currentPassword` against the DB row's stored `passwordHash`, validates `newPassword` against `PasswordPolicy` and the account's `username`, updates via `administratorDao.updatePasswordHash(...)`, and zeroes both `char[]` buffers in `finally`.
- **Login, Persistent Lockout & Session Lifecycle:**
  - `login(String username, char[] password)` always zeroes `password` in `finally`. Looks up `administratorDao.findByUsername(username)` and rejects missing/inactive accounts.
  - Checks `admin.getLockedUntil()`: if non-null and `Instant.now().isBefore(lockedUntil)`, immediately throws `AuthorizationException` reporting remaining cooldown **without** evaluating the password hash or altering the counter.
  - On invalid password: if an earlier cooldown expired (`lockedUntil != null && !Instant.now().isBefore(lockedUntil)`), resets baseline to `failedLoginAttempts = 1` with `lockedUntil = null`; otherwise increments `failedLoginAttempts`. On the **5th consecutive failure**, sets `lockedUntil = Instant.now().plus(Duration.ofMinutes(15))`; persists via `administratorDao.recordFailedLogin(...)`.
  - On valid password: calls `administratorDao.resetLoginFailures(admin.getId())` and stores refreshed sanitized session (`AdminSummary`).
  - `logout()` clears the in-memory admin session back to Visitor Mode (`currentAdmin = null`).
  - `requireAuthenticatedAdmin()`: requires non-null session **and** reloads `administratorDao.findById(currentAdmin.id())` to confirm the account still exists, matches `username` case-insensitively, and has `isActive() == true`; otherwise clears session to Visitor Mode and throws `AuthorizationException` (closing mid-session deactivation loopholes).
- **Restore Session Revalidation (`AuthService.revalidateCurrentSessionAfterRestore`):**
  - Invoked by `BackupService.restoreBackup()` **only after** swap succeeds. `BackupService.restoreBackup()` enforces `requireAuthenticatedAdmin()` **at entry before restoration begins**.
  - `revalidateCurrentSessionAfterRestore()` must **not** call `requireAuthenticatedAdmin()` and must **not** require the prior session to remain valid in the restored database.
  - If `currentAdmin == null`, leaves session cleared (`Visitor Mode`).
  - Otherwise looks up `administratorDao.findById(currentAdmin.id())`:
    - Preserves (and refreshes) the session **only** if all three pass:
      1. Account exists for `currentAdmin.id()`,
      2. Restored `username` matches `currentAdmin.username()` **case-insensitively** (`equalsIgnoreCase`), preventing silent privilege cross-mapping when another DB reuses numeric IDs, AND
      3. Restored account is active (`isActive() == true`).
    - Otherwise clears the session cleanly (`currentAdmin = null`) and returns to **Visitor Mode** without throwing.
  - If `BackupManager.restoreBackup()` **fails** before/during swap, `BackupManager` preserves the original database and `BackupService` does **not** discard the live administrator session.

### 3.2 Registry, Positive-ID Validation, Code Generation & Lifecycle Services (`#1`–`#4`)
- **Service-Level Positive-ID Validation:** Every service method accepting an entity identifier (`id`, `artisanId`, `productId`, `originId`, `categoryId`, `storyId`, `saleId`, `adminId`) validates `id != null && id > 0` up front (throwing `ValidationException`) before calling any `Sqlite*Dao.findById(Long)`.
- **Collision-Safe Business-Code Generation (`#1`, `#2`, `#9`):**
  - `artisan_code`, `product_sku`, and `sale_reference` enforce case-insensitive uniqueness (`UNIQUE COLLATE NOCASE`).
  - Helper generators (`ART-YYYY-NNNN`, `SKU-YYYY-NNNN`, `SAL-YYYY-NNNN`) scan existing records for the year to propose/advance past the highest occupied sequence number.
  - Because `JdbcSupport.translateSqlException` translates **both** `UNIQUE` constraint violations and `FOREIGN KEY` / `SQLITE_CONSTRAINT_TRIGGER` violations into `DuplicateOrConflictException`:
    1. Services pre-validate referenced entities and active status *before* calling `insert(...)` so invalid references throw `ValidationException` / `DuplicateOrConflictException` immediately without entering retry loops.
    2. For **user-supplied** codes, any `DuplicateOrConflictException` is propagated immediately without retry.
    3. For **auto-generated** codes, upon `DuplicateOrConflictException`, the service checks `findByCode` / `findBySku` / `findByReference` (and/or cause verification) to confirm whether an actual case-insensitive `UNIQUE` code collision occurred: retry proceeds (bounded `MAX_RETRIES = 10`, advancing sequence past occupied codes) **only** on confirmed code collision; non-code trigger/FK failures abort immediately and are never retried.
- **`ArtisanService` (`#1`):** Validates `Artisan`; exposes `findPotentialDuplicates(fullName, region)` warning check without blocking distinct registrations; supports `ACTIVE`/`ARCHIVED` transitions and `ON DELETE RESTRICT` delete.
- **`CraftCategoryService` (`#3`, `#10`):** Authorized administrators may **add, rename/update, archive, and reactivate** craft categories while preserving Phase 2 constraints (`ON DELETE RESTRICT`, `trg_origin_active_category_*`, `trg_product_active_refs_*`).
- **`CraftOriginService` (`#3`):** Enforces positive IDs and `ACTIVE` `CraftCategory` on creation, category reassignment, and reactivation (`ARCHIVED -> ACTIVE`).
- **`ProductService` (`#2`):**
  - Enforces `ACTIVE` `Artisan`, `ACTIVE` `CraftOrigin`, and `ACTIVE` parent `CraftCategory` on registration **and** whenever `artisanId` or `originId` is changed to a new reference.
  - Preserves the approved rule that **editing unrelated product fields** (`name`, `description`, `materials`, `unitPrice`, `status`, `productSku`) on an existing product whose unchanged `artisan` / `origin` / `craft_category` was later archived **remains permitted**, subject to existing schema triggers (`trg_product_active_refs_upd` and Option A `trg_product_artisan_immutable`).
  - Enforces confirmed **Option A** ownership (`artisan_id` immutable once `sales_records` or product-linked `artisan_stories` exist), `MoneySantim` bounds (`<= 100,000,000.00 ETB`), and manual `ProductStatus` updates.
- **`ArtisanStoryService` (`#4`):** Validates positive IDs and enforces `story.artisanId == product.artisanId` when `productId != null`; duplicate story titles allowed.

### 3.3 Offline Digital Identity, QR Services (`#5`, `#6`) & Discovery (`#7`, `#8`)
- **`OfflinePassportQrFormatter` implements `QrPayloadFormatter` (`com.tibeb.service`):**
  - Builds exact **9-line** `\n`-delimited UTF-8 plain text (**no trailing `\n`**, zero `\r`), applying `Normalizer.Form.NFC`, collapsing `\r`/`\n`/`\t`/`\p{IsWhite_Space}+` to a single ASCII space ` `, and trimming.
  - Location formatting: `<town_or_community>, <region>` when `town_or_community` is non-blank after normalization; `<region>` alone (no `", "`) when `town_or_community` is empty/whitespace.
  - Codepoint- and surrogate-pair-safe UTF-8 byte caps (`Product <= 100 B`, `Artisan <= 110 B`, `Origin <= 90 B`, `Craft Category <= 60 B`, `Materials <= 130 B`; `Story` fills remainder up to `850` total UTF-8 bytes with `... [Full story in TIBEB Desktop: <passport_code>]`, never splitting a multi-byte UTF-8 sequence or UTF-16 surrogate pair).
  - Deterministic story selection: (1) latest product-linked story (`product_id == product.id`) -> (2) latest artisan general story (`artisan_id == product.artisan_id AND product_id IS NULL`) -> (3) `craftOrigin.getCulturalBackground()` -> (4) `"Recorded in TIBEB Ethiopian Craft Registry."`, using `updated_at DESC, id DESC` tie-breaking.
  - Computes 64-char lowercase SHA-256 hex digest strictly over the UTF-8 bytes of the formatted `qr_payload`.
- **`DigitalIdentityService` (`#5`):**
  - `issuePassport(long productId)`: Admin-only (`ACTIVE` products only — rejects `UNAVAILABLE` and `ARCHIVED`, rejects duplicate passport), system-generates `passport_code` in `TIBEB-YYYY-NNNNNN` format derived from year + `product.getId()`.
  - Standardized methods: `isSnapshotStale(long productId)`, `refreshPassportSnapshot(long productId)`, `revokePassport(long productId)`, `reactivatePassport(long productId)` (blocked by `trg_identity_block_reactivate_archived` while product is `ARCHIVED`), `findByProductId(long productId)`.
  - Staleness rule: compares live `OfflinePassportQrFormatter.computeChecksum(snapshot)` against stored `payloadChecksum`; changing `craft_origins.cultural_background` marks stale **only** when that fallback is actually selected (not when shadowed by a story), while deleting a selected story recomputes against the new fallback and marks stale when payload changes.
- **`QrCodeService` (`#6`):**
  - Admin-only ZXing `QRCodeWriter` (`CHARACTER_SET=UTF-8`, `ERROR_CORRECTION=M`, `MARGIN=2`) generating `BufferedImage` previews and PNG exports.
  - **Revoked-Passport Policy:** Rendering (`BufferedImage`) and PNG export are permitted **only** when `DigitalIdentity.getStatus() == IdentityStatus.ACTIVE`; requesting preview or PNG export for a `REVOKED` (or missing) digital identity throws `ValidationException`.
- **`ProductStoryAccessService` (`#7`) & `CatalogueService` (`#8`):** Visitor-accessible read-only lookup and multi-criteria search.

### 3.4 `SalesService` (`#9`), `ReportService` & `BackupService` (`#10`)
- **`SalesService` (`#9`):**
  - Admin-only; validates positive `productId`/`saleId`; requires `products.status == ProductStatus.ACTIVE` (recording sales leaves `products.status == ACTIVE`).
  - Rejects **future sale dates** (`saleDate.isAfter(LocalDate.now())`), accepts `LocalDate.now()`.
  - Enforces bounded `quantity` (`1..1,000,000`), bounded `unitPrice` (`0..10^10` santim), exact `totalAmount = quantity * unitPrice`, and explicitly entered `0 <= artisanEarning <= totalAmount`.
  - Append-only `voidSale(long saleId, String voidReason)` requires non-blank `voidReason` and active admin ID; blocks voiding an already-`VOIDED` sale.
- **`ReportService` & Polymorphic Report Contracts (`com.tibeb.service`, `#10`):**
  - **Contracts (without modifying locked parameterless `ReportQueryDao`):**
    - `public record ReportFilter(LocalDate fromDate, LocalDate toDate, SaleRecordStatus saleRecordStatus)`: `ReportFilter.all()` has all `null`; validates `fromDate != null && toDate != null && fromDate.isAfter(toDate)` -> `ValidationException`; null `filter` normalizes to `ReportFilter.all()`.
    - `public record ReportTableData(String title, List<String> headers, List<List<String>> rows, List<String> summaryLines)`
    - `public interface ReportGenerator<T>`: `String getReportTitle(); List<String> getColumnHeaders(); ReportTableData generate(ReportFilter filter);`
  - **Per-Report Behavior & Filtered Summary Consistency:**
    1. `RegisteredArtisansReport` — **Intentionally all-time cumulative registry report** backed directly by parameterless `ReportQueryDao.fetchArtisanReport()`. Validates `filter` bounds, ignores date/sale-status filters, and appends `"Scope: All-Time Cumulative Registry Snapshot (date/sale-status filters apply only to Sales & Earnings Report)"` in `summaryLines`. Empty DB produces 0 rows with zeroed totals.
    2. `RegisteredProductsReport` — **Intentionally all-time cumulative catalog report** backed by parameterless `ReportQueryDao.fetchProductReport()` (includes `voidedCount`). Same all-time scope metadata and empty-DB behavior.
    3. `CraftCategoriesReport` — **Intentionally all-time cumulative taxonomy report** backed by parameterless `ReportQueryDao.fetchCategoryReport()`. Same all-time scope metadata and empty-DB behavior.
    4. `SalesAndEarningsReport` — **Filter-aware sales audit report** backed by `SaleRecordDao.findLedgerViews(filter.saleRecordStatus())` with Java-side inclusive `saleDate` filtering (`fromDate <= saleDate <= toDate`). Recomputes summary metrics directly from the filtered `List<SaleLedgerView>` stream using `Math.addExact` / `MoneySantim.add` partitioned by `SaleRecordStatus`:
       - Recorded totals (`recordedCount`, `recordedUnits`, `recordedTotalAmount`, `recordedArtisanEarnings`) include `RECORDED` rows only.
       - Voided audit totals (`voidedCount`, `voidedUnits`, `voidedTotalAmount`) summarize `VOIDED` rows explicitly excluded from revenue/earnings.
       - When unfiltered (`fromDate == null && toDate == null && saleRecordStatus == null`), recomputed metrics match parameterless `ReportQueryDao.fetchSalesAuditSummary()` identically.
       - **Voided Sales Representation:** When `saleRecordStatus` is `null` or `VOIDED`, voided ledger rows render an explicit `[VOIDED]` marker/status label alongside `voidReason`, `voidedAt`, and `voidedByUsername`.
  - **`CsvReportExporter`:** RFC-4180 CSV + spreadsheet formula-injection neutralization: prepends `'` before quoting whenever a cell starts with `=`, `+`, `-`, `@`, `\t`, or `\r`, then applies RFC-4180 quoting (`"` doubled) across headers, data rows, and summary rows while preserving UTF-8 Ge'ez text.
- **`BackupService` (`#10`):**
  - Enforces `authService.requireAuthenticatedAdmin()` **at entry** of `createBackup` and `restoreBackup` *before* touching backup files.
  - On `restoreBackup` success, invokes `authService.revalidateCurrentSessionAfterRestore()`. On failure, `BackupManager` preserves the original database and `AuthService` retains the current admin session.

---

## 4. PBKDF2 Benchmarking Methodology (JDK `24.0.2`)

- **Approved Candidates:** `210,000`, `310,000`, and `600,000` iterations of `PBKDF2WithHmacSHA256` (16-byte `SecureRandom` salt, 256-bit key).
- **Benchmark Protocol:**
  1. Run on this target Windows environment under Oracle JDK `24.0.2`.
  2. Perform **warm-up derivations** (at least 5 unmeasured derivations per candidate).
  3. Execute **at least 10 timed measurements** per candidate (`210,000`, `310,000`, `600,000`).
  4. Report **median latency and measurement spread** (min, Q1/Q3 or IQR, max, range/stddev in ms).
  5. Lock default iteration constant to the **highest** candidate whose median latency keeps interactive login responsive (`<= 350 ms`, preferring `600,000` OWASP baseline if `<= 350 ms`), encoding iterations per row.

---

## 5. Expanded Service-Level Test & Authorization Strategy (`src/test/java/com/tibeb/service/`)

1. **`AuthServiceAndSecurityTest`:**
   - **Atomic First-Admin Creation & Concurrency:** Sequential `count == 0` success vs. initialized-DB `DuplicateOrConflictException`; multi-threaded race test (`ExecutorService` + `CountDownLatch`) firing simultaneous `createFirstAdministrator` calls through `AdministratorDao.insertFirstIfEmpty`, asserting **exactly 1 winner**, `N - 1` `DuplicateOrConflictException`s, and `countAll() == 1`, plus rollback test on write failure.
   - **`PasswordPolicy`:** Rejects `< 12` chars, **blank/whitespace-only `>= 12`-char passwords**, weak/common denylist passwords, and case-insensitive username reuse (`AdminOne` vs `adminone`); **accepts** valid `>= 12`-char passwords including `> 128`-char passphrases, uniform characters, all-lowercase, and full-name substrings.
   - **`PasswordHasher` & Benchmark:** 256-bit `PBKDF2WithHmacSHA256` round-trip, unique salts, multi-iteration backward compatibility (`210k`/`310k`/`600k`), malformed-hash rejection, constant-time compare, `char[]` zeroing on both success and exception paths, plus JDK `24.0.2` benchmark (`>= 5` warm-ups, `>= 10` timed runs, median & spread).
   - **Lockout & Session Lifecycle:**
     - 5 failures trigger 15-minute cooldown persisted across new `AuthService` instances.
     - During cooldown (`now < lockedUntil`): even a **valid** password is rejected with remaining cooldown and counter unchanged.
     - Post-cooldown: wrong password resets `failedLoginAttempts = 1` and `lockedUntil = null`; valid password resets `failedLoginAttempts = 0` and signs in.
     - **`logout()` & re-login:** `logout()` immediately clears session and blocks Admin methods; subsequent `login()` restores access.
     - **Mid-session deactivation:** Deactivating the currently signed-in admin in DB causes the next `requireAuthenticatedAdmin()` call to clear session and throw `AuthorizationException`.
     - **Account Management:** `listAdministrators()` returns sanitized `AdminSummary` records (zero `passwordHash`), `changePassword()` verifies current password / enforces `PasswordPolicy` / invalidates old password, `setAdminActive(lastAdminId, false)` protects the last active admin, and full Visitor-Mode `AuthorizationException` coverage spans every Admin service (`#1`–`#6`, `#9`, `#10`) while `#7` & `#8` succeed as Visitor.

2. **`QrCanonicalizationAndServiceTest`:**
   - **Canonical Format:** Exact **9 lines**, `\n`-delimited, **no trailing `\n`**, zero `\r`.
   - **Location Formatting:** Non-empty `town_or_community` -> `<town>, <region>`; empty/whitespace `town_or_community` -> `<region>` without `", "`.
   - **Unicode Normalization & Safe Truncation:** NFD (`e\u0301`) vs NFC (`\u00E9`) produce identical normalized strings and identical SHA-256 checksums; per-field UTF-8 byte caps (`100/110/90/60/130`) and total `<= 850` UTF-8 bytes verified with 3-byte Ge'ez script and 4-byte supplementary surrogate pairs without ever splitting a surrogate pair or multi-byte codepoint.
   - **Deterministic Story Priority & Tie-Breaking:** Verifies product story -> artisan general story -> `craft_origins.cultural_background` -> `"Recorded in TIBEB Ethiopian Craft Registry."`, including `updated_at DESC, id DESC` tie-breaking.
   - **Targeted Staleness (`isSnapshotStale` & `refreshPassportSnapshot`):** Verifies `craft_origins.cultural_background` changes mark stale **only when used as the selected fallback** (and NOT when shadowed by a story); verifies product-story deletion shifts fallback & marks stale; verifies zero false staleness on price/status/SKU/contact/sales/unrelated-story edits; verifies `ACTIVE`-only `issuePassport` (`UNAVAILABLE` & `ARCHIVED` rejected), `TIBEB-YYYY-NNNNNN`, and `REVOKED -> ACTIVE` block while `ARCHIVED`.
   - **ZXing PNG Round-Trip & `REVOKED` Guard:** `QrCodeService` exports PNG for max-850-byte Ge'ez `ACTIVE` passport and `QRCodeReader` (`DecodeHintType.CHARACTER_SET = UTF-8`) decodes back byte-for-byte identical canonical payload; rendering or exporting PNG for a `REVOKED` identity is rejected (`ValidationException`).

3. **`RegistrySalesAndReportServiceTest`:**
   - **Positive-ID Validation & Multi-Step Rollback:** Rejects `null`/`<= 0` IDs before DAO calls (`ValidationException`); verifies mid-transaction failures roll back cleanly without partial DB changes.
   - **Code Generation & Collision Handling:** Pre-occupied code advancement (`ART-2026-0001` -> `0002`), case-insensitive `COLLATE NOCASE` collision detection (`art-2026-0001`), retry exhaustion failure, user-supplied duplicate rejection, and verifying trigger/FK `DuplicateOrConflictException` is **not** retried as a code collision.
   - **Registry & Product Rules:** `CraftCategoryService` add/rename/archive respecting triggers; `ArtisanService` duplicate hint; `ProductService` Option A immutability, active-ref validation on create/reassign, **and** editing unrelated product fields when unchanged references were later archived; `ArtisanStoryService` ownership check.
   - **Sales Validation (`SalesService`):** `ACTIVE`-only product rule, `LocalDate.now()` accepted vs `LocalDate.now().plusDays(1)` future date rejected, quantity/santim overflow/earning `<= total` bounds, append-only `voidSale` (`voidReason` required, double-void rejected), product remains `ACTIVE` after sale.
   - **Reports & CSV Formula Neutralization (`ReportService`):**
     - **Empty DB** runs across all 4 `ReportGenerator`s (zero errors, explicit all-time scope lines on the 3 aggregate reports).
     - `ReportFilter` invalid `fromDate > toDate` rejection; `SalesAndEarningsReport` date-range & `SaleRecordStatus` filtering with recalculated recorded/voided totals matching `ReportQueryDao.fetchSalesAuditSummary()` when unfiltered, and rendering `[VOIDED]` audit details.
     - **All 6 CSV formula-injection prefixes** (`=`, `+`, `-`, `@`, `\t`, `\r`) neutralized with `'` **plus** combined RFC-4180 quoting (`"`, `,`, `\n`) and Ge'ez UTF-8 fidelity across headers, data, and summary lines.
   - **Backup/Restore & All 5 Session-Revalidation Outcomes:**
     - Visitor Mode rejected at `createBackup`/`restoreBackup` entry (`requireAuthenticatedAdmin()`).
     - (1) Missing admin in restored DB -> clears session to Visitor Mode;
     - (2) Deactivated admin (`active = 0`) in restored DB -> clears session to Visitor Mode;
     - (3) Matching numeric `id` with different `username` in restored DB -> clears session to Visitor Mode;
     - (4) Active matching `id` + case-insensitive `username` -> preserves session;
     - (5) Failed restore (corrupt/future `user_version`) -> preserves original DB **and** keeps current admin session intact.
