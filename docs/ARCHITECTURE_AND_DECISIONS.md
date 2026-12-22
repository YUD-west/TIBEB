# TIBEB — Architecture & Engineering Decisions

**Status:** Phase 2 Architecture Complete & Locked (Awaiting Explicit Phase 3 Authorization)  
**Authoritative Requirements:** `TIBEB Project Proposal-2.pdf` (10 approved functionalities only)  
**Detailed Specs:** [PHASE_2_DATABASE_ARCHITECTURE.md](PHASE_2_DATABASE_ARCHITECTURE.md) (`v3.2`) and [PHASE_2_OOP_AND_GUI_ARCHITECTURE.md](PHASE_2_OOP_AND_GUI_ARCHITECTURE.md) (`v1.2`)

---

## 1. Confirmed Product & Security Decisions

1. **Public/Visitor Mode vs. Administrator Mode**
   - Application launches in **Visitor Mode** (read-only access to **#7 Product Story Access** and **#8 Product Catalogue & Search**).
   - **Admin Sign In** unlocks management of functionalities **#1–#6, #9, and #10**, with an explicit **Return to Visitor Mode** action.
   - Authorization is enforced in the **service layer** (`AuthService.requireAuthenticatedAdmin()`), never solely by hiding GUI controls.
2. **First-Run Administrator Setup & Password Security**
   - No hardcoded default username or password.
   - When `administrators` has 0 rows, first-run Admin setup creates the initial administrator using salted `PBKDF2WithHmacSHA256` (benchmarked in Phase 3/4 on JDK `24.0.2` at `600,000` OWASP baseline vs. `310,000` and `210,000` iterations, encoded per-row).
   - Password policy requires **minimum 12 characters** and blocks weak/common passwords, with **no mandatory character-combination formula**; `5` consecutive failed login attempts trigger a persistent `15`-minute cooldown.
3. **Clean Initial Database**
   - Production SQLite database (`%LOCALAPPDATA%\TIBEB\tibeb.db`) starts with empty operational tables (seeding only standardized `craft_categories` taxonomy metadata).
   - Test records live exclusively inside automated JUnit test runs using isolated temporary/in-memory databases.
4. **Photo Attachments Excluded**
   - Structured text/numeric records and exported QR PNG images only.

## 2. Locked Data & Technical Architecture Rules

1. **Exact Financial Arithmetic (`santim` Integer Minor Units)**
   - All monetary values (`unit_price_santim`, `total_amount_santim`, `artisan_earning_santim`) use bounded 64-bit SQLite `INTEGER` minor units (`1 ETB = 100 santim`; `1 <= quantity <= 1,000,000`, `0 <= unit_price_santim <= 10,000,000,000`), preventing IEEE-754 `REAL` rounding and integer overflow.
   - `sales_records.total_amount_santim` is `GENERATED ALWAYS AS (quantity * unit_price_santim) STORED`.
   - `artisan_earning_santim` is explicitly entered (`<= total_amount_santim`); no commission rates, percentages, or profit-sharing formulas are invented.
   - `sales_records` is append-only (`RECORDED -> VOIDED` with `void_reason`, `voided_at`, `voided_by_admin_id`) and restricted to `ACTIVE` products.
2. **Product Status vs. Multi-Unit Sales & Artisan Ownership (Option A)**
   - `products.status` (`ACTIVE | UNAVAILABLE | ARCHIVED`) is managed explicitly by administrators and never auto-flipped to `SOLD` by recording sales.
   - Strict 3NF ownership: `products.artisan_id` cannot be reassigned once `sales_records` or product-linked `artisan_stories` exist (Option A).
3. **Deletion Protection & Archival Lifecycle**
   - `artisans`, `craft_categories`, and `craft_origins` support `ACTIVE`/`ARCHIVED` statuses (`ON DELETE RESTRICT` from dependent tables).
   - `artisan_stories.artisan_id` uses `ON DELETE RESTRICT` (not `CASCADE`), and `artisan_stories.product_id` uses `ON DELETE SET NULL` with triggers enforcing `story.artisan_id == product.artisan_id`.
   - `digital_identities.product_id` uses **`ON DELETE RESTRICT`** (`ACTIVE` <-> `REVOKED` lifecycle; reactivating `REVOKED` is blocked while product is `ARCHIVED`).
4. **JDBC Transactions, WAL-Safe Backup & Verified Restore**
   - Connections configure `SQLiteConfig` (`enforceForeignKeys(true)`, `setBusyTimeout(5000)`, `TransactionMode.IMMEDIATE`) with `conn.setAutoCommit(false)` for multi-step writes (no conflicting manual `BEGIN IMMEDIATE`).
   - Database uses `PRAGMA journal_mode = WAL`; backups check `PRAGMA wal_checkpoint(TRUNCATE)` (`busy == 0`), run `VACUUM INTO`, and validate `PRAGMA integrity_check` + source `user_version` (`1..TARGET_VERSION`) before atomic promotion.
5. **Offline Self-Contained QR Passport (Option A)**
   - Canonical 9-line UTF-8 plain-text payload (`<= 850` bytes, NFC-normalized, whitespace-collapsed, ZXing ECC `M`), deterministic story selection (`updated_at DESC, id DESC`), and payload-only SHA-256 `payload_checksum`.
6. **JDK 24 Native Access & Module Verification**
   - `sqlite-jdbc` requires `--enable-native-access=ALL-UNNAMED` on JDK 24; core `FlatLaf` is pure Java unless optional `FlatNativeLibrary` is enabled.
   - Tests, shaded JAR manifest, and `jpackage` use `--enable-native-access=ALL-UNNAMED` (verified with `--illegal-native-access=deny`), and JDK modules are measured via `jdeps`.

---

## 3. Owner-Approved Phase 4 Amendments & Bounded Extensions (2026-12-04)

*(Historical Phase 2 decisions in §§1–2 remain preserved above. These explicit project-owner approvals govern Phase 4 planning and implementation.)*

1. **Final Confirmed Password Policy (Erratum to Phase 2 OOP v1.2 §3.2):**
   - Minimum **12 characters**; no additional maximum length requirement.
   - No mandatory character-class combination formula, no uniform-character rejection rule, and no full-name reuse rejection rule.
   - Rejects blank/whitespace-only passwords, common/weak passwords (denylist), and case-insensitive username reuse.
   - Preserves `PBKDF2WithHmacSHA256`, 16-byte `SecureRandom` salt, 256-bit derived key, constant-time `MessageDigest.isEqual`, `char[]` buffer cleanup, JDK `24.0.2` benchmarking (`210k`/`310k`/`600k`), and 5-failure / 15-minute persistent lockout.
2. **Bounded Phase 4 DAO Extension (`AdministratorDao.insertFirstIfEmpty(Administrator)`):**
   - Authorized addition of `AdministratorDao.insertFirstIfEmpty(Administrator)` in `AdministratorDao` / `SqliteAdministratorDao` using one `TransactionManager.inWriteTransaction` connection for atomic `SELECT COUNT(*) == 0` + `INSERT INTO administrators` (throwing `DuplicateOrConflictException` when initialized), preserving strict service/DAO layer isolation without altering any other DAO methods or schema rules.
