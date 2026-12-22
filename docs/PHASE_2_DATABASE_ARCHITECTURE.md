# TIBEB — Phase 2, Step 1: Final Database Architecture Design

**Project:** TIBEB – Ethiopian Artisan Digital Identity and Craft Storytelling Platform  
**Document Version:** 3.2 (Final Locked Architecture)  
**Status:** Design Complete & Locked (Awaiting Explicit Phase 3 Authorization)  
**Target Directory:** `C:\Users\Administrator\Desktop\TIBEB`  
**Database Engine:** Embedded SQLite via `org.xerial:sqlite-jdbc:3.54.1.0` (JDBC)  
**Runtime Database Path:** `%LOCALAPPDATA%\TIBEB\tibeb.db`

> **Strict Boundary Notice:** All SQL DDL in this document is **architecture documentation only**. No `.sql` schema files, `.db` files, or Java implementation classes have been created.

---

## 1. Confirmed Architectural & Product Decisions

1. **Product Artisan Ownership (Strict 3NF, Confirmed Option A):** `sales_records` stores `product_id` only; artisan attribution resolves via `products.artisan_id`. Reassigning `products.artisan_id` is blocked once either `sales_records` or product-linked `artisan_stories` exist (pre-sale draft stories must be explicitly unlinked or deleted before reassignment).
2. **Digital Identity Deletion (`ON DELETE RESTRICT`):** Once a product has an issued `digital_identities` row, the product cannot be deleted; administrators revoke (`REVOKED`) and archive (`ARCHIVED`) instead. Reactivating a `REVOKED` identity is blocked while its parent product is `ARCHIVED`.
3. **Sales Corrections (Append-Only Voiding):** `sales_records` rows cannot be deleted or edited after creation. Erroneous entries transition `RECORDED -> VOIDED` with mandatory `void_reason`, `voided_at`, and `voided_by_admin_id`. Voided rows remain visible in historical reports and audit views.
4. **Sales Availability Rule:** New sales records are allowed **only** when `products.status = 'ACTIVE'` (both `UNAVAILABLE` and `ARCHIVED` products are blocked from new sales).
5. **Archival Lifecycle:** `artisans`, `craft_categories`, and `craft_origins` support `ACTIVE` and `ARCHIVED` statuses. Archived records (and origins whose parent category is `ARCHIVED`) cannot be used for new registrations or product origin reassignments.
6. **Duplicate Artisans:** No strict uniqueness constraint on `(full_name, region, town_or_community)`; the service layer checks for case-insensitive duplicates and warns the administrator before creation.
7. **Controlled Craft Categories (`craft_categories` Reference Table):** Added `craft_categories` (8th table) referenced by `craft_origins.craft_category_id` (`ON DELETE RESTRICT`), pre-populated during initial schema creation with standardized Ethiopian craft categories and extendable/archivable by authorized administrators.
8. **Cultural Notes:** Retain `products.description`, `craft_origins.cultural_background`, and `artisan_stories`; no separate `cultural_notes` column on `products`.
9. **Administrator Password & Login Protection:** Minimum **12 characters**, weak/common password blocklist, no mandatory character-combination formula, salted `PBKDF2WithHmacSHA256` (benchmarked on JDK 24 during Phase 3/4 using `600,000` OWASP baseline vs. `310,000` and `210,000` iterations, stored per-row), and **5 consecutive failed logins trigger a 15-minute cooldown** persisted in SQLite (`failed_login_attempts`, `locked_until`).
10. **Story Titles:** Duplicate story titles are allowed.
11. **Financial Arithmetic & Overflow Bounds:** All monetary values use SQLite `INTEGER` minor units (`santim`, `1 ETB = 100 santim`) with explicit upper bounds (`quantity <= 1,000,000`, `unit_price_santim <= 10,000,000,000`), guaranteeing exact 64-bit integer arithmetic with zero `REAL` promotion.
12. **Offline Self-Contained QR (Option A):** UTF-8 plain-text passport (`<= 850` bytes), deterministic story selection, canonical formatting & escaping, no web backend/hosting, and payload-only SHA-256 checksum.
13. **Backup & Restore Scope:** Automatic WAL-safe pre-migration backup plus Admin-only **Export Database Backup** and **Verified Restore** inside `#10 Administrative Management`.
14. **Clean Start & Photo Exclusion:** Initial operational tables start completely empty (only `craft_categories` taxonomy rows are seeded); zero fake records; zero hardcoded admin credentials; no photo attachments.

---

## 2. Entity Relationships & Cardinalities

```text
+-------------------+ 1       0..* +-------------------+ *       1 +-------------------+ *     1 +-------------------+
|     artisans      |◄─────────────|     products      |──────────►|   craft_origins   |────────►| craft_categories  |
+-------------------+              +-------------------+           +-------------------+         +-------------------+
         | 1                                | 1       | 1
         |                                  |         |
         | 0..*                             | 0..*    | 0..1
         ▼                                  ▼         ▼
+-------------------+              +-------------------+    +--------------------+
|  artisan_stories  |◄─ ─ 0..1 ─ ─ | (optional link)   |    | digital_identities |
+-------------------+              +-------------------+    +--------------------+
                                            | 1
                                            | 0..*
                                            ▼
                                   +-------------------+ *     0..1 +--------------------+
                                   |   sales_records   |───────────►|   administrators   |
                                   +-------------------+ (voided by)+--------------------+
```

---

## 3. Complete Table Specifications & Proposed DDL (Documentation Only)

### Table 1: `artisans`
- **Purpose:** Ethiopian artisan profiles, geographic locations, craft specialties, and archival state.
- **Keys & Constraints:** PK `id`; `UNIQUE` `artisan_code COLLATE NOCASE`; `status IN ('ACTIVE', 'ARCHIVED')`; `years_experience` in `0..100`.
- **Deletion / Update:** `ON DELETE RESTRICT` from `products` and `artisan_stories`; retire via `status = 'ARCHIVED'`.

```sql
CREATE TABLE IF NOT EXISTS artisans (
    id                INTEGER PRIMARY KEY AUTOINCREMENT,
    artisan_code      TEXT    NOT NULL UNIQUE COLLATE NOCASE
                              CHECK (length(trim(artisan_code)) > 0),
    full_name         TEXT    NOT NULL CHECK (length(trim(full_name)) > 0),
    region            TEXT    NOT NULL CHECK (length(trim(region)) > 0),
    town_or_community TEXT    NOT NULL DEFAULT '',
    craft_specialty   TEXT    NOT NULL CHECK (length(trim(craft_specialty)) > 0),
    years_experience  INTEGER NOT NULL DEFAULT 0
                              CHECK (years_experience >= 0 AND years_experience <= 100),
    background_bio    TEXT    NOT NULL DEFAULT '',
    contact_info      TEXT    NOT NULL DEFAULT '',
    status            TEXT    NOT NULL DEFAULT 'ACTIVE'
                              CHECK (status IN ('ACTIVE', 'ARCHIVED')),
    created_at        TEXT    NOT NULL,
    updated_at        TEXT    NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_artisans_name_region
    ON artisans(full_name COLLATE NOCASE, region COLLATE NOCASE);
CREATE INDEX IF NOT EXISTS idx_artisans_status
    ON artisans(status);
```

---

### Table 2: `craft_categories`
- **Purpose:** Standardized Ethiopian traditional craft taxonomy with controlled administrative extension and archival.
- **Keys & Constraints:** PK `id`; `UNIQUE` `name COLLATE NOCASE`; `is_system IN (0, 1)`; `status IN ('ACTIVE', 'ARCHIVED')`.
- **Deletion / Update:** `ON DELETE RESTRICT` from `craft_origins`. System categories seeded once at initial schema creation (`Traditional Weaving`, `Pottery`, `Wood Carving`, `Metalwork & Crosses`, `Basketry`, `Leatherwork`, `Jewelry`, `Traditional Painting & Manuscripts`, `Other`). Archiving a category blocks new `craft_origins` AND new/reassigned `products` referencing origins in that category.

```sql
CREATE TABLE IF NOT EXISTS craft_categories (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    name        TEXT    NOT NULL UNIQUE COLLATE NOCASE
                        CHECK (length(trim(name)) > 0),
    description TEXT    NOT NULL DEFAULT '',
    is_system   INTEGER NOT NULL DEFAULT 0 CHECK (is_system IN (0, 1)),
    status      TEXT    NOT NULL DEFAULT 'ACTIVE'
                        CHECK (status IN ('ACTIVE', 'ARCHIVED')),
    created_at  TEXT    NOT NULL,
    updated_at  TEXT    NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_categories_status
    ON craft_categories(status);
```

---

### Table 3: `craft_origins`
- **Purpose:** Regional origin profiles linked to a standardized `craft_category`, storing cultural background, traditional techniques, and archival state.
- **Keys & Constraints:** PK `id`; FK `craft_category_id -> craft_categories(id)` (`ON DELETE RESTRICT`); `UNIQUE (origin_name COLLATE NOCASE, region COLLATE NOCASE, craft_category_id)`; `status IN ('ACTIVE', 'ARCHIVED')`.
- **Deletion / Update:** `ON DELETE RESTRICT` from `products`; trigger blocks creating or reassigning origins under an `ARCHIVED` category.

```sql
CREATE TABLE IF NOT EXISTS craft_origins (
    id                     INTEGER PRIMARY KEY AUTOINCREMENT,
    origin_name            TEXT    NOT NULL CHECK (length(trim(origin_name)) > 0),
    region                 TEXT    NOT NULL CHECK (length(trim(region)) > 0),
    craft_category_id      INTEGER NOT NULL REFERENCES craft_categories(id) ON DELETE RESTRICT,
    cultural_background    TEXT    NOT NULL CHECK (length(trim(cultural_background)) > 0),
    traditional_techniques TEXT    NOT NULL DEFAULT '',
    status                 TEXT    NOT NULL DEFAULT 'ACTIVE'
                                   CHECK (status IN ('ACTIVE', 'ARCHIVED')),
    created_at             TEXT    NOT NULL,
    updated_at             TEXT    NOT NULL,
    UNIQUE (origin_name COLLATE NOCASE, region COLLATE NOCASE, craft_category_id)
);

CREATE INDEX IF NOT EXISTS idx_origins_category_region
    ON craft_origins(craft_category_id, region COLLATE NOCASE);
CREATE INDEX IF NOT EXISTS idx_origins_status
    ON craft_origins(status);
```

---

### Table 4: `products`
- **Purpose:** Handmade products linked strictly to an `artisan` and `craft_origin`, storing materials, description, bounded integer price (`santim`), and manual availability status.
- **Keys & Constraints:** PK `id`; `UNIQUE` `product_sku COLLATE NOCASE`; FKs `artisan_id -> artisans(id)` and `origin_id -> craft_origins(id)` (`ON DELETE RESTRICT`); `0 <= unit_price_santim <= 10000000000` (max `100,000,000.00 ETB`); `status IN ('ACTIVE', 'UNAVAILABLE', 'ARCHIVED')`.
- **Deletion / Update:**
  - `ON DELETE RESTRICT` from `digital_identities` and `sales_records`.
  - Triggers block inserting or reassigning products under an `ARCHIVED` artisan, an `ARCHIVED` origin, **or an origin whose `craft_category` is `ARCHIVED`**.
  - Trigger blocks changing `products.artisan_id` once `sales_records` or product-linked `artisan_stories` exist (confirmed Option A).
  - Recording sales never auto-mutates `products.status`.

```sql
CREATE TABLE IF NOT EXISTS products (
    id                INTEGER PRIMARY KEY AUTOINCREMENT,
    product_sku       TEXT    NOT NULL UNIQUE COLLATE NOCASE
                              CHECK (length(trim(product_sku)) > 0),
    name              TEXT    NOT NULL CHECK (length(trim(name)) > 0),
    artisan_id        INTEGER NOT NULL REFERENCES artisans(id) ON DELETE RESTRICT,
    origin_id         INTEGER NOT NULL REFERENCES craft_origins(id) ON DELETE RESTRICT,
    materials         TEXT    NOT NULL CHECK (length(trim(materials)) > 0),
    description       TEXT    NOT NULL DEFAULT '',
    unit_price_santim INTEGER NOT NULL
                              CHECK (unit_price_santim >= 0 AND unit_price_santim <= 10000000000),
    status            TEXT    NOT NULL DEFAULT 'ACTIVE'
                              CHECK (status IN ('ACTIVE', 'UNAVAILABLE', 'ARCHIVED')),
    created_at        TEXT    NOT NULL,
    updated_at        TEXT    NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_products_artisan ON products(artisan_id);
CREATE INDEX IF NOT EXISTS idx_products_origin  ON products(origin_id);
CREATE INDEX IF NOT EXISTS idx_products_name    ON products(name COLLATE NOCASE);
CREATE INDEX IF NOT EXISTS idx_products_status  ON products(status);
```

---

### Table 5: `artisan_stories`
- **Purpose:** Cultural narratives of artisan backgrounds, skills, techniques, and traditions (general or product-specific). Duplicate titles allowed.
- **Keys & Constraints:** PK `id`; FK `artisan_id -> artisans(id)` (`ON DELETE RESTRICT`); nullable FK `product_id -> products(id)` (`ON DELETE SET NULL`); `story_type IN ('BACKGROUND', 'TECHNIQUE', 'HERITAGE')`.
- **Triggers:** Enforce `artisan_id == products.artisan_id` whenever `product_id IS NOT NULL`.

```sql
CREATE TABLE IF NOT EXISTS artisan_stories (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    artisan_id INTEGER NOT NULL REFERENCES artisans(id) ON DELETE RESTRICT,
    product_id INTEGER          REFERENCES products(id) ON DELETE SET NULL,
    title      TEXT    NOT NULL CHECK (length(trim(title)) > 0),
    story_type TEXT    NOT NULL CHECK (story_type IN ('BACKGROUND', 'TECHNIQUE', 'HERITAGE')),
    narrative  TEXT    NOT NULL CHECK (length(trim(narrative)) > 0),
    created_at TEXT    NOT NULL,
    updated_at TEXT    NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_stories_lookup
    ON artisan_stories(artisan_id, product_id, updated_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS idx_stories_product
    ON artisan_stories(product_id, updated_at DESC, id DESC);
```

---

### Table 6: `digital_identities`
- **Purpose:** 1:1 digital product passport, canonical offline QR payload (`<= 850` UTF-8 bytes), and SHA-256 payload checksum.
- **Keys & Constraints:** PK `id`; `UNIQUE` FK `product_id -> products(id)` (`ON DELETE RESTRICT`); `UNIQUE` `passport_code COLLATE NOCASE`; `length(CAST(qr_payload AS BLOB)) <= 850`; `length(payload_checksum) = 64`; `status IN ('ACTIVE', 'REVOKED')`.
- **Deletion / Update:** `passport_code` is immutable once issued. Identities are revoked (`REVOKED`), never deleted. **Reactivating (`REVOKED -> ACTIVE`) is blocked by trigger and service while `products.status = 'ARCHIVED'`.** Archiving a product keeps an already-`ACTIVE` passport verifiable for existing physical tags/collectors unless explicitly revoked by an admin.

```sql
CREATE TABLE IF NOT EXISTS digital_identities (
    id               INTEGER PRIMARY KEY AUTOINCREMENT,
    product_id       INTEGER NOT NULL UNIQUE REFERENCES products(id) ON DELETE RESTRICT,
    passport_code    TEXT    NOT NULL UNIQUE COLLATE NOCASE
                             CHECK (length(trim(passport_code)) > 0),
    qr_payload       TEXT    NOT NULL
                             CHECK (length(trim(qr_payload)) > 0
                                AND length(CAST(qr_payload AS BLOB)) <= 850),
    payload_checksum TEXT    NOT NULL CHECK (length(payload_checksum) = 64),
    status           TEXT    NOT NULL DEFAULT 'ACTIVE'
                             CHECK (status IN ('ACTIVE', 'REVOKED')),
    issued_at        TEXT    NOT NULL,
    updated_at       TEXT    NOT NULL
);
```

---

### Table 7: `sales_records`
- **Purpose:** Append-only ledger of product sales, distribution channels, and explicitly entered artisan earnings (`santim`).
- **Financial Bounds & Overflow Prevention:**
  - `1 <= quantity <= 1,000,000`
  - `0 <= unit_price_santim <= 10,000,000,000` (`10^10` santim = `100,000,000.00 ETB`)
  - Maximum `total_amount_santim = 10^6 * 10^10 = 10^16` santim, safely below signed 64-bit integer limit (`9.22 * 10^18`), preventing SQLite `INTEGER -> REAL` promotion on overflow.
  - `0 <= artisan_earning_santim <= quantity * unit_price_santim` (no invented formulas).
- **Deletion / Update:** Triggers require `products.status = 'ACTIVE'` on insert, prohibit `DELETE`, prohibit mutating core/financial columns, and prohibit reverting `VOIDED`.

```sql
CREATE TABLE IF NOT EXISTS sales_records (
    id                     INTEGER PRIMARY KEY AUTOINCREMENT,
    sale_reference         TEXT    NOT NULL UNIQUE COLLATE NOCASE
                                   CHECK (length(trim(sale_reference)) > 0),
    product_id             INTEGER NOT NULL REFERENCES products(id) ON DELETE RESTRICT,
    quantity               INTEGER NOT NULL CHECK (quantity > 0 AND quantity <= 1000000),
    unit_price_santim      INTEGER NOT NULL
                                   CHECK (unit_price_santim >= 0 AND unit_price_santim <= 10000000000),
    total_amount_santim    INTEGER GENERATED ALWAYS AS (quantity * unit_price_santim) STORED,
    artisan_earning_santim INTEGER NOT NULL CHECK (artisan_earning_santim >= 0
                                   AND artisan_earning_santim <= quantity * unit_price_santim),
    distribution_channel   TEXT    NOT NULL CHECK (distribution_channel IN
                                   ('TOURIST', 'MUSEUM', 'EXPORTER', 'LOCAL_SHOP', 'OTHER')),
    destination_info       TEXT    NOT NULL DEFAULT '',
    sale_date              TEXT    NOT NULL CHECK (sale_date GLOB '[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]'),
    notes                  TEXT    NOT NULL DEFAULT '',
    record_status          TEXT    NOT NULL DEFAULT 'RECORDED'
                                   CHECK (record_status IN ('RECORDED', 'VOIDED')),
    void_reason            TEXT    NOT NULL DEFAULT '',
    voided_at              TEXT,
    voided_by_admin_id     INTEGER REFERENCES administrators(id) ON DELETE RESTRICT,
    created_at             TEXT    NOT NULL,
    CHECK (
        (record_status = 'RECORDED' AND length(trim(void_reason)) = 0 AND voided_at IS NULL AND voided_by_admin_id IS NULL)
        OR
        (record_status = 'VOIDED' AND length(trim(void_reason)) > 0 AND voided_at IS NOT NULL AND voided_by_admin_id IS NOT NULL)
    )
);

CREATE INDEX IF NOT EXISTS idx_sales_product_date
    ON sales_records(product_id, sale_date DESC);
CREATE INDEX IF NOT EXISTS idx_sales_status_date
    ON sales_records(record_status, sale_date DESC);
```

---

### Table 8: `administrators`
- **Purpose:** Authorized administrator accounts and persistent failed-login cooldown state.
- **Keys & Constraints:** PK `id`; `UNIQUE` `username COLLATE NOCASE` (`>= 3` chars); `active IN (0, 1)`; `failed_login_attempts >= 0`.

```sql
CREATE TABLE IF NOT EXISTS administrators (
    id                    INTEGER PRIMARY KEY AUTOINCREMENT,
    username              TEXT    NOT NULL UNIQUE COLLATE NOCASE
                                  CHECK (length(trim(username)) >= 3),
    password_hash         TEXT    NOT NULL CHECK (length(password_hash) > 0),
    full_name             TEXT    NOT NULL CHECK (length(trim(full_name)) > 0),
    active                INTEGER NOT NULL DEFAULT 1 CHECK (active IN (0, 1)),
    failed_login_attempts INTEGER NOT NULL DEFAULT 0 CHECK (failed_login_attempts >= 0),
    locked_until          TEXT,
    created_at            TEXT    NOT NULL,
    updated_at            TEXT    NOT NULL
);
```

---

### Proposed Integrity Triggers (Documentation Only)

```sql
-- 1. Prevent creating or reassigning craft_origins under an ARCHIVED craft_category
CREATE TRIGGER IF NOT EXISTS trg_origin_active_category_ins
BEFORE INSERT ON craft_origins
BEGIN
    SELECT RAISE(ABORT, 'Cannot register craft origin under an archived category')
    WHERE (SELECT status FROM craft_categories WHERE id = NEW.craft_category_id) != 'ACTIVE';
END;

CREATE TRIGGER IF NOT EXISTS trg_origin_active_category_upd
BEFORE UPDATE OF craft_category_id ON craft_origins
WHEN NEW.craft_category_id != OLD.craft_category_id
BEGIN
    SELECT RAISE(ABORT, 'Cannot reassign craft origin to an archived category')
    WHERE (SELECT status FROM craft_categories WHERE id = NEW.craft_category_id) != 'ACTIVE';
END;

CREATE TRIGGER IF NOT EXISTS trg_origin_active_category_reactivate
BEFORE UPDATE OF status ON craft_origins
WHEN OLD.status = 'ARCHIVED' AND NEW.status = 'ACTIVE'
BEGIN
    SELECT RAISE(ABORT, 'Cannot reactivate craft origin while its craft category is archived')
    WHERE (SELECT status FROM craft_categories WHERE id = NEW.craft_category_id) != 'ACTIVE';
END;

-- 2. Prevent registering or reassigning products under ARCHIVED artisans, ARCHIVED origins, or origins with ARCHIVED categories
CREATE TRIGGER IF NOT EXISTS trg_product_active_refs_ins
BEFORE INSERT ON products
BEGIN
    SELECT RAISE(ABORT, 'Cannot register product under an archived artisan')
    WHERE (SELECT status FROM artisans WHERE id = NEW.artisan_id) != 'ACTIVE';

    SELECT RAISE(ABORT, 'Cannot register product under an archived craft origin')
    WHERE (SELECT status FROM craft_origins WHERE id = NEW.origin_id) != 'ACTIVE';

    SELECT RAISE(ABORT, 'Cannot register product under a craft origin whose category is archived')
    WHERE (SELECT cc.status
           FROM craft_origins co
           JOIN craft_categories cc ON cc.id = co.craft_category_id
           WHERE co.id = NEW.origin_id) != 'ACTIVE';
END;

CREATE TRIGGER IF NOT EXISTS trg_product_active_refs_upd
BEFORE UPDATE OF artisan_id, origin_id ON products
BEGIN
    SELECT RAISE(ABORT, 'Cannot reassign product to an archived artisan')
    WHERE NEW.artisan_id != OLD.artisan_id
      AND (SELECT status FROM artisans WHERE id = NEW.artisan_id) != 'ACTIVE';

    SELECT RAISE(ABORT, 'Cannot reassign product to an archived craft origin')
    WHERE NEW.origin_id != OLD.origin_id
      AND (SELECT status FROM craft_origins WHERE id = NEW.origin_id) != 'ACTIVE';

    SELECT RAISE(ABORT, 'Cannot reassign product to a craft origin whose category is archived')
    WHERE NEW.origin_id != OLD.origin_id
      AND (SELECT cc.status
           FROM craft_origins co
           JOIN craft_categories cc ON cc.id = co.craft_category_id
           WHERE co.id = NEW.origin_id) != 'ACTIVE';
END;

-- 3. Enforce strict 3NF product artisan immutability once sales or product-linked stories exist (Confirmed Option A)
CREATE TRIGGER IF NOT EXISTS trg_product_artisan_immutable
BEFORE UPDATE OF artisan_id ON products
WHEN NEW.artisan_id != OLD.artisan_id
BEGIN
    SELECT RAISE(ABORT, 'Cannot reassign product artisan after sales records or product-linked stories exist')
    WHERE EXISTS (SELECT 1 FROM sales_records WHERE product_id = OLD.id)
       OR EXISTS (SELECT 1 FROM artisan_stories WHERE product_id = OLD.id);
END;

-- 4. Enforce story.artisan_id == product.artisan_id when product_id is present
CREATE TRIGGER IF NOT EXISTS trg_story_product_artisan_ins
BEFORE INSERT ON artisan_stories
WHEN NEW.product_id IS NOT NULL
BEGIN
    SELECT RAISE(ABORT, 'Story artisan_id must match product artisan_id')
    WHERE NEW.artisan_id != (SELECT artisan_id FROM products WHERE id = NEW.product_id);
END;

CREATE TRIGGER IF NOT EXISTS trg_story_product_artisan_upd
BEFORE UPDATE OF artisan_id, product_id ON artisan_stories
WHEN NEW.product_id IS NOT NULL
BEGIN
    SELECT RAISE(ABORT, 'Story artisan_id must match product artisan_id')
    WHERE NEW.artisan_id != (SELECT artisan_id FROM products WHERE id = NEW.product_id);
END;

-- 5. Keep passport_code immutable and block reactivating REVOKED identity while product is ARCHIVED
CREATE TRIGGER IF NOT EXISTS trg_identity_passport_immutable
BEFORE UPDATE OF passport_code ON digital_identities
WHEN NEW.passport_code != OLD.passport_code
BEGIN
    SELECT RAISE(ABORT, 'passport_code is immutable once issued');
END;

CREATE TRIGGER IF NOT EXISTS trg_identity_block_reactivate_archived
BEFORE UPDATE OF status ON digital_identities
WHEN OLD.status = 'REVOKED' AND NEW.status = 'ACTIVE'
BEGIN
    SELECT RAISE(ABORT, 'Cannot reactivate digital identity while its product is archived')
    WHERE (SELECT status FROM products WHERE id = NEW.product_id) = 'ARCHIVED';
END;

-- 6. Enforce ACTIVE-only new sales and append-only sales_records ledger
CREATE TRIGGER IF NOT EXISTS trg_sales_require_active_product
BEFORE INSERT ON sales_records
BEGIN
    SELECT RAISE(ABORT, 'New sales can only be recorded for ACTIVE products')
    WHERE (SELECT status FROM products WHERE id = NEW.product_id) != 'ACTIVE';
END;

CREATE TRIGGER IF NOT EXISTS trg_sales_append_only_delete
BEFORE DELETE ON sales_records
BEGIN
    SELECT RAISE(ABORT, 'Sales records are append-only and cannot be deleted; void erroneous entries instead');
END;

CREATE TRIGGER IF NOT EXISTS trg_sales_append_only_update
BEFORE UPDATE ON sales_records
BEGIN
    SELECT RAISE(ABORT, 'Sales core fields are immutable; only RECORDED -> VOIDED transition is permitted')
    WHERE OLD.record_status = 'VOIDED'
       OR NEW.record_status != 'VOIDED'
       OR NEW.sale_reference != OLD.sale_reference
       OR NEW.product_id != OLD.product_id
       OR NEW.quantity != OLD.quantity
       OR NEW.unit_price_santim != OLD.unit_price_santim
       OR NEW.artisan_earning_santim != OLD.artisan_earning_santim
       OR NEW.distribution_channel != OLD.distribution_channel
       OR NEW.destination_info != OLD.destination_info
       OR NEW.sale_date != OLD.sale_date
       OR NEW.notes != OLD.notes
       OR NEW.created_at != OLD.created_at;
END;

-- 7. Prevent deactivating or deleting the last active administrator
CREATE TRIGGER IF NOT EXISTS trg_admin_prevent_last_deactivate
BEFORE UPDATE OF active ON administrators
WHEN OLD.active = 1 AND NEW.active = 0
BEGIN
    SELECT RAISE(ABORT, 'Cannot deactivate the last active administrator')
    WHERE (SELECT COUNT(*) FROM administrators WHERE active = 1) <= 1;
END;

CREATE TRIGGER IF NOT EXISTS trg_admin_prevent_last_delete
BEFORE DELETE ON administrators
WHEN OLD.active = 1
BEGIN
    SELECT RAISE(ABORT, 'Cannot delete the last active administrator')
    WHERE (SELECT COUNT(*) FROM administrators WHERE active = 1) <= 1;
END;
```

---

## 4. Operational, Security & Data Integrity Policies

### 4.1 JDBC Transaction Strategy (Single Coherent Implementation)
- **No Conflicting `BEGIN IMMEDIATE` Calls:** `DatabaseManager` configures `org.sqlite.SQLiteConfig`:
  - `config.enforceForeignKeys(true);` (`PRAGMA foreign_keys = ON` per connection)
  - `config.setBusyTimeout(5000);`
  - `config.setTransactionMode(SQLiteConfig.TransactionMode.IMMEDIATE);`
- **How Transactions Execute:**
  - Read operations run with `conn.setAutoCommit(true)` (no write lock acquired).
  - Multi-statement write operations run inside `TransactionManager.inWriteTransaction(...)` which sets `conn.setAutoCommit(false)` — because `TransactionMode.IMMEDIATE` is set on `SQLiteConfig`, `sqlite-jdbc` automatically issues `BEGIN IMMEDIATE` on the first statement.
  - `conn.commit()` commits on success; `conn.rollback()` runs on any `Throwable`, followed by restoring `autoCommit` / closing the connection cleanly. Manual `stmt.execute("BEGIN IMMEDIATE")` is **never** mixed with `setAutoCommit(false)`.

### 4.2 Database Initialization, WAL & Schema Versioning
- **Initialization:** Creates `%LOCALAPPDATA%\TIBEB\` and `%LOCALAPPDATA%\TIBEB\backups\`. Configures `PRAGMA journal_mode = WAL;` and `PRAGMA synchronous = NORMAL;`.
- **Versioning:** Uses `PRAGMA user_version` (`TARGET_VERSION = 1`).
  - If `user_version == 0`: creates initial schema + triggers + standardized `craft_categories` taxonomy inside a write transaction and sets `user_version = 1`.
  - If `1 <= user_version < TARGET_VERSION`: runs WAL-safe backup (Section 4.3), then executes sequential transactional migrations and updates `user_version`.
  - **Unsupported Future Schema Rejection:** If `user_version > TARGET_VERSION`, startup **aborts immediately** with an explicit error dialog (`"Database schema version is newer than this version of TIBEB"`), never opening or modifying the file.

### 4.3 Hardened WAL Backup & Verified Windows Restore Procedure
- **WAL-Safe Backup (`BackupService.createBackup`):**
  1. Execute `PRAGMA wal_checkpoint(TRUNCATE);` and **read the returned 3-column row `(busy, log, checkpointed)`**.
     - If `busy != 0`, retry briefly (up to 3 short attempts); if still `busy != 0`, **abort backup** and raise `PersistenceException` (never proceed silently on an incomplete checkpoint).
  2. Execute `VACUUM INTO '<escaped-temp-backup-path>';` writing to a temporary `.bak.tmp` file in `%LOCALAPPDATA%\TIBEB\backups\` (or user-selected target folder).
  3. **Validate the generated backup file:** Open `<temp-backup-path>` in a separate read-only `SQLiteConfig` connection (`readOnly = true`), execute `PRAGMA integrity_check;` (must return single row `"ok"`), verify `PRAGMA user_version` equals the source database's current `user_version` (`1 <= version <= TARGET_VERSION`), and verify all 8 core tables exist in `sqlite_master`.
  4. Atomically rename/move `<temp-backup-path>` to the final `.db` backup file (`Files.move(..., ATOMIC_MOVE, REPLACE_EXISTING)` with clean temp cleanup on failure).

- **Verified Windows Restore (`BackupService.restoreBackup`):**
  1. Require authenticated Administrator confirmation (`AuthService.requireAuthenticatedAdmin()`).
  2. **Pre-Validate Candidate Backup (Read-Only):** Open candidate file read-only; verify `PRAGMA integrity_check;` returns `"ok"`, verify `1 <= PRAGMA user_version <= TARGET_VERSION` (**reject unsupported future versions or uninitialized `0` files**), and verify all 8 required tables exist.
  3. **Exclusive Lock & Safety Snapshot:** Acquire `DatabaseManager` exclusive maintenance lock. Create a pre-restore safety backup (`VACUUM INTO`) if live DB is healthy, then close **all** open JDBC connections (`DatabaseManager.shutdownConnections()`) so Windows releases all file handles on `tibeb.db`, `tibeb.db-wal`, and `tibeb.db-shm`.
  4. **Same-Volume Staging & Safe File Replacement:**
     - Copy candidate backup to `%LOCALAPPDATA%\TIBEB\tibeb.db.restore.tmp` (same volume as `tibeb.db`).
     - Delete stale `tibeb.db-wal` and `tibeb.db-shm` (must not exist when opening the restored file).
     - Move current `tibeb.db` -> `%LOCALAPPDATA%\TIBEB\tibeb.db.prev.tmp`.
     - Move `tibeb.db.restore.tmp` -> `tibeb.db` (`REPLACE_EXISTING`, `ATOMIC_MOVE` where supported).
  5. **Interrupted / Failed Replacement Recovery:**
     - If step 4 fails after moving `tibeb.db` to `tibeb.db.prev.tmp`, immediately move `tibeb.db.prev.tmp` back to `tibeb.db` and clean up `.restore.tmp`.
     - Additionally, on **every startup**, `DatabaseManager` checks for orphaned `tibeb.db.prev.tmp` / `tibeb.db.restore.tmp`: if `tibeb.db` is missing and `tibeb.db.prev.tmp` exists, it restores `tibeb.db.prev.tmp` automatically before opening SQLite and logs a recovery notice.
  6. **Post-Restore Verification:** Reopen `DatabaseManager` (`WAL`, `foreign_keys = ON`), run `PRAGMA integrity_check;`, apply forward migrations if `1 <= user_version < TARGET_VERSION`, remove `tibeb.db.prev.tmp` only after verification succeeds, and revalidate the current Admin session against the restored `administrators` table.

### 4.4 Integrity Boundary Clarification (Application vs. Direct OS File Access)
- **Enforced by TIBEB (Application-Level Integrity):** SQLite `CHECK` constraints, `FOREIGN KEY` constraints (`PRAGMA foreign_keys = ON`), `BEFORE` triggers, and `AuthService` guards protect data integrity against application logic errors, UI bypasses, and invalid workflows executed through TIBEB.
- **Outside Application Control (Direct OS File Access):** A standard SQLite database file stored under `%LOCALAPPDATA%\TIBEB\` is not encrypted or protected against an authenticated local Windows OS user opening `tibeb.db` directly with external SQLite tools (where `PRAGMA foreign_keys = OFF` or `DROP TRIGGER` could be executed outside TIBEB).

### 4.5 Exact QR Canonicalization & Snapshot Consistency Specification

#### A. Canonical Payload Format (9 Lines, `\n` Line Feed Only, No Trailing `\n`)
```text
TIBEB DIGITAL PRODUCT PASSPORT
Passport ID: <passport_code>
Product: <product_name>
Artisan: <artisan_full_name> (<location>)
Origin: <origin_name>, <origin_region>
Craft Category: <craft_category_name>
Materials: <materials>
Story: <story_summary>
TIBEB Desktop Lookup: <passport_code>
```
- `<location>` = `<town_or_community>, <region>` if `town_or_community` is non-empty after normalization, else `<region>`.

#### B. Normalization, Escaping & UTF-8 Byte Budgeting
1. **Unicode & Whitespace Normalization:** Every variable field is normalized via `Normalizer.normalize(raw, Normalizer.Form.NFC)`, then all `\r`, `\n`, `\t`, and consecutive Unicode whitespace (`\p{IsWhite_Space}+`) are replaced with a single ASCII space ` ` (`U+0020`) and trimmed. This prevents newline injection into labeled passport lines.
2. **UTF-8 Encoding & Hard Cap (`<= 850` bytes):** Payload is serialized in `StandardCharsets.UTF_8` and encoded with ZXing `QRCodeWriter` (`CHARACTER_SET = UTF-8`, `ERROR_CORRECTION = M`, `MARGIN = 2`).
3. **Codepoint-Safe Field Caps & Truncation:** To preserve Ethiopic (Ge'ez) multi-byte UTF-8 characters without splitting surrogate pairs or multi-byte sequences:
   - Byte-cap allocations: `Product` <= 100 B, `Artisan` <= 110 B, `Origin` <= 90 B, `Craft Category` <= 60 B, `Materials` <= 130 B.
   - `Story:` receives the entire remaining budget up to `850` total UTF-8 bytes; if exceeded, it truncates at the last space boundary (or whole Unicode codepoint boundary) fitting `... [Full story in TIBEB Desktop: <passport_code>]`.

#### C. Deterministic Story Selection
1. `artisan_stories` where `product_id = :productId` ordered by `updated_at DESC, id DESC LIMIT 1`.
2. Else `artisan_stories` where `artisan_id = :artisanId AND product_id IS NULL` ordered by `updated_at DESC, id DESC LIMIT 1`.
3. Else `craft_origins.cultural_background` for `products.origin_id`.
4. Else `"Recorded in TIBEB Ethiopian Craft Registry."`.

#### D. Exact Stale-Snapshot Comparison Rules
- `payload_checksum` stores the lowercase 64-character hex `SHA-256` digest of `qr_payload.getBytes(StandardCharsets.UTF_8)`.
- Live check runs `OfflinePassportQrFormatter.format(liveState)` from current DB values and compares `SHA256(livePayload)` to `digital_identities.payload_checksum`.
- **Changes that MUST invalidate the snapshot (mark stale):**
  - Editing `products.name`, `products.materials`, `products.origin_id` (changing origin/category), `artisans.full_name`, `artisans.town_or_community`, `artisans.region`, `craft_origins.origin_name`, `craft_origins.region`, `craft_origins.craft_category_id`, or `craft_categories.name`.
  - Adding a newer story that wins deterministic selection, editing the currently selected story's `narrative`, **or deleting the currently selected story** (since deletion shifts the deterministic selector to an older story, `cultural_background`, or fallback text, altering `Story:` and changing the SHA-256 checksum).
  - Editing `craft_origins.cultural_background` when no story exists and `cultural_background` is the active fallback.
- **Changes that MUST NOT invalidate the snapshot:**
  - Editing `products.unit_price_santim`, `products.description`, `products.status`, `products.product_sku`, `artisans.craft_specialty`, `artisans.years_experience`, `artisans.background_bio`, `artisans.contact_info`, `artisans.status`, `craft_origins.traditional_techniques`, `craft_origins.status`, `digital_identities.status` (`ACTIVE`/`REVOKED` is evaluated independently), `sales_records`, or `administrators`.
  - Adding, editing, or deleting **non-selected** stories (e.g., an older story when a newer story still ranks first, or stories on other products).

---

## 5. Traceability Matrix (10 Approved Functionalities)

| # | Approved Functionality | Supporting Tables | Enforced Integrity & Authorization Rules |
| :--- | :--- | :--- | :--- |
| **1** | **Artisan Registration & Management** | `artisans` | Unique `artisan_code`; duplicate-name warning; `ACTIVE`/`ARCHIVED`; `ON DELETE RESTRICT`; Admin required. |
| **2** | **Product Registration & Management** | `products`, `artisans`, `craft_origins`, `craft_categories` | Unique `product_sku`; blocks archived artisan/origin/category; `artisan_id` immutable after sales or product-linked stories (Option A); bounded `santim`; Admin required. |
| **3** | **Craft Origin & Cultural Information** | `craft_origins`, `craft_categories` | Controlled categories; unique `(origin_name, region, craft_category_id)`; `ACTIVE`/`ARCHIVED`; Admin required. |
| **4** | **Artisan Story Management** | `artisan_stories`, `artisans`, `products` | Duplicate titles allowed; triggers enforce `story.artisan_id == product.artisan_id`; `ON DELETE RESTRICT` from `artisans`; Admin required. |
| **5** | **Digital Product Identity** | `digital_identities`, `products` | 1:1 `UNIQUE(product_id)`; immutable `passport_code`; `ON DELETE RESTRICT`; blocks `REVOKED -> ACTIVE` while product `ARCHIVED`; Admin required. |
| **6** | **QR Code Generation** | `digital_identities`, `products`, `artisans`, `craft_origins`, `craft_categories`, `artisan_stories` | Deterministic story selection; NFC/whitespace canonicalization; `<= 850` byte cap; payload-only SHA-256; offline ZXing PNG export; Admin required. |
| **7** | **Product Story Access** | `digital_identities`, `products`, `artisans`, `craft_origins`, `craft_categories`, `artisan_stories` | Visitor & Admin read-only lookup by `passport_code`, `product_sku`, or catalogue item; shows full origin, artisan, all stories, and `REVOKED` notice if revoked. |
| **8** | **Product Catalogue & Search** | `products`, `artisans`, `craft_origins`, `craft_categories`, `digital_identities` | Visitor & Admin search/filter by craft category, origin, region, artisan, status, and keyword. |
| **9** | **Sales & Product Records** | `sales_records`, `products`, `artisans`, `administrators` | `ACTIVE` products only; bounded integer `santim` (`<= 10^10`, qty `<= 10^6`); append-only (`RECORDED`/`VOIDED`); Admin required. |
| **10** | **Administrative Management & Reports** | `administrators`, `craft_categories`, `artisans`, `craft_origins`, `products`, `sales_records` | First-run Admin creation; 12+ char PBKDF2 + 5-fail/15-min lockout; last-admin guard; category management; WAL Backup/Restore; Reports incl. voided audit data. |

---

## 6. Architecture Lock & Phase 3 Readiness

All Phase 2 architectural decisions are resolved and locked:
- **Pre-Sale Artisan Reassignment (Confirmed Option A):** `products.artisan_id` cannot be reassigned once either `sales_records` or product-linked `artisan_stories` exist (enforced by `trg_product_artisan_immutable` and `ProductService`).
- **PBKDF2 Benchmarking Approved for Phase 3/4:** `PasswordHasher` will benchmark `PBKDF2WithHmacSHA256` on this environment's JDK `24.0.2` using `600,000` (OWASP baseline) compared against `310,000` and `210,000` iterations, selecting the baseline that maintains strong security with responsive interactive latency (~150–350 ms) while encoding iterations per row.
- **No Unresolved Architectural Decisions Remain.** Ready for Phase 3 upon explicit project-owner authorization.
