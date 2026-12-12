-- Phase 2: users and refresh tokens.
CREATE TABLE users (
    id                     UUID PRIMARY KEY,
    first_name             VARCHAR(100) NOT NULL,
    last_name              VARCHAR(100) NOT NULL,
    email                  VARCHAR(254) NOT NULL,
    normalized_email       VARCHAR(254) NOT NULL,
    password_hash          VARCHAR(100) NOT NULL,
    role                   VARCHAR(20)  NOT NULL CHECK (role IN ('USER', 'ADMIN', 'SYSTEM')),
    status                 VARCHAR(20)  NOT NULL CHECK (status IN ('ACTIVE', 'DISABLED')),
    verification_status    VARCHAR(20)  NOT NULL CHECK (verification_status IN ('PENDING', 'VERIFIED', 'REJECTED')),
    virtual_account_number VARCHAR(10)  NOT NULL,
    created_at             TIMESTAMPTZ  NOT NULL,
    updated_at             TIMESTAMPTZ  NOT NULL,
    version                BIGINT       NOT NULL,
    CONSTRAINT uq_users_normalized_email UNIQUE (normalized_email),
    CONSTRAINT uq_users_virtual_account UNIQUE (virtual_account_number)
);

-- Refresh tokens are stored only as SHA-256 hashes. A family links every token produced by rotation
-- from one login, so reuse of an old token can revoke the whole family.
CREATE TABLE refresh_tokens (
    id           UUID PRIMARY KEY,
    user_id      UUID        NOT NULL REFERENCES users (id),
    family_id    UUID        NOT NULL,
    token_hash   VARCHAR(64) NOT NULL,
    issued_at    TIMESTAMPTZ NOT NULL,
    expires_at   TIMESTAMPTZ NOT NULL,
    used_at      TIMESTAMPTZ,
    revoked_at   TIMESTAMPTZ,
    CONSTRAINT uq_refresh_token_hash UNIQUE (token_hash)
);
CREATE INDEX ix_refresh_tokens_family ON refresh_tokens (family_id);
CREATE INDEX ix_refresh_tokens_user ON refresh_tokens (user_id);
