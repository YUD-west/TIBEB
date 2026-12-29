-- TIBEB Forward Migration: Schema Version 1 -> Version 2
-- Preserves all existing operational records and administrators while adding
-- administrator email tracking, normal user_accounts (USER role), and Google external_identities.

ALTER TABLE administrators ADD COLUMN email TEXT;
ALTER TABLE administrators ADD COLUMN email_verified INTEGER NOT NULL DEFAULT 0 CHECK (email_verified IN (0, 1));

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
