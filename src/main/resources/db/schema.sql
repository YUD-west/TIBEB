-- TIBEB Initial SQLite Schema (Version 1)
-- Aligned with PHASE_2_DATABASE_ARCHITECTURE.md v3.2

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

CREATE TABLE IF NOT EXISTS administrators (
    id                    INTEGER PRIMARY KEY AUTOINCREMENT,
    username              TEXT    NOT NULL UNIQUE COLLATE NOCASE
                                  CHECK (length(trim(username)) >= 3),
    email                 TEXT,
    email_verified        INTEGER NOT NULL DEFAULT 0 CHECK (email_verified IN (0, 1)),
    password_hash         TEXT    NOT NULL CHECK (length(password_hash) > 0),
    full_name             TEXT    NOT NULL CHECK (length(trim(full_name)) > 0),
    active                INTEGER NOT NULL DEFAULT 1 CHECK (active IN (0, 1)),
    failed_login_attempts INTEGER NOT NULL DEFAULT 0 CHECK (failed_login_attempts >= 0),
    locked_until          TEXT,
    created_at            TEXT    NOT NULL,
    updated_at            TEXT    NOT NULL
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_administrators_email
    ON administrators(lower(trim(email)))
    WHERE email IS NOT NULL AND length(trim(email)) > 0;

CREATE TABLE IF NOT EXISTS user_accounts (
    id                    INTEGER PRIMARY KEY AUTOINCREMENT,
    email                 TEXT    NOT NULL UNIQUE COLLATE NOCASE
                                  CHECK (length(trim(email)) >= 5),
    password_hash         TEXT,
    full_name             TEXT    NOT NULL CHECK (length(trim(full_name)) > 0),
    role                  TEXT    NOT NULL DEFAULT 'USER' CHECK (role = 'USER'),
    email_verified        INTEGER NOT NULL DEFAULT 0 CHECK (email_verified IN (0, 1)),
    active                INTEGER NOT NULL DEFAULT 1 CHECK (active IN (0, 1)),
    failed_login_attempts INTEGER NOT NULL DEFAULT 0 CHECK (failed_login_attempts >= 0),
    locked_until          TEXT,
    created_at            TEXT    NOT NULL,
    updated_at            TEXT    NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_user_accounts_active
    ON user_accounts(active);

CREATE TABLE IF NOT EXISTS external_identities (
    id             INTEGER PRIMARY KEY AUTOINCREMENT,
    provider       TEXT    NOT NULL CHECK (provider IN ('GOOGLE')),
    subject        TEXT    NOT NULL CHECK (length(trim(subject)) > 0),
    email          TEXT    NOT NULL CHECK (length(trim(email)) >= 5),
    email_verified INTEGER NOT NULL CHECK (email_verified = 1),
    admin_id       INTEGER          REFERENCES administrators(id) ON DELETE CASCADE,
    user_id        INTEGER          REFERENCES user_accounts(id) ON DELETE CASCADE,
    created_at     TEXT    NOT NULL,
    updated_at     TEXT    NOT NULL,
    UNIQUE (provider, subject),
    CHECK ((admin_id IS NOT NULL AND user_id IS NULL) OR (admin_id IS NULL AND user_id IS NOT NULL))
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_ext_id_provider_admin
    ON external_identities(provider, admin_id) WHERE admin_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS idx_ext_id_provider_user
    ON external_identities(provider, user_id) WHERE user_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_ext_id_email
    ON external_identities(email COLLATE NOCASE);

-- Integrity Triggers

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

CREATE TRIGGER IF NOT EXISTS trg_product_artisan_immutable
BEFORE UPDATE OF artisan_id ON products
WHEN NEW.artisan_id != OLD.artisan_id
BEGIN
    SELECT RAISE(ABORT, 'Cannot reassign product artisan after sales records or product-linked stories exist')
    WHERE EXISTS (SELECT 1 FROM sales_records WHERE product_id = OLD.id)
       OR EXISTS (SELECT 1 FROM artisan_stories WHERE product_id = OLD.id);
END;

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

CREATE TRIGGER IF NOT EXISTS trg_admin_email_unique_vs_users_ins
BEFORE INSERT ON administrators
WHEN NEW.email IS NOT NULL AND length(trim(NEW.email)) > 0
BEGIN
    SELECT RAISE(ABORT, 'Email address already belongs to another TIBEB account')
    WHERE EXISTS (
        SELECT 1 FROM user_accounts
        WHERE lower(trim(email)) = lower(trim(NEW.email))
    );
END;

CREATE TRIGGER IF NOT EXISTS trg_admin_email_unique_vs_users_upd
BEFORE UPDATE OF email ON administrators
WHEN NEW.email IS NOT NULL AND length(trim(NEW.email)) > 0
BEGIN
    SELECT RAISE(ABORT, 'Email address already belongs to another TIBEB account')
    WHERE EXISTS (
        SELECT 1 FROM user_accounts
        WHERE lower(trim(email)) = lower(trim(NEW.email))
    );
END;

CREATE TRIGGER IF NOT EXISTS trg_user_email_unique_vs_admins_ins
BEFORE INSERT ON user_accounts
BEGIN
    SELECT RAISE(ABORT, 'Email address already belongs to another TIBEB account')
    WHERE EXISTS (
        SELECT 1 FROM administrators
        WHERE email IS NOT NULL AND length(trim(email)) > 0
          AND lower(trim(email)) = lower(trim(NEW.email))
    );
END;

CREATE TRIGGER IF NOT EXISTS trg_user_email_unique_vs_admins_upd
BEFORE UPDATE OF email ON user_accounts
BEGIN
    SELECT RAISE(ABORT, 'Email address already belongs to another TIBEB account')
    WHERE EXISTS (
        SELECT 1 FROM administrators
        WHERE email IS NOT NULL AND length(trim(email)) > 0
          AND lower(trim(email)) = lower(trim(NEW.email))
    );
END;
