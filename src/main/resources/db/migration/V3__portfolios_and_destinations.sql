-- Phase 3: portfolios (named pots inside PaySplit) and destinations (the user's split rules).
CREATE TABLE portfolios (
    id         UUID PRIMARY KEY,
    user_id    UUID         NOT NULL REFERENCES users (id),
    name       VARCHAR(80)  NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL,
    version    BIGINT       NOT NULL,
    CONSTRAINT uq_portfolio_name_per_user UNIQUE (user_id, name)
);

CREATE TABLE destinations (
    id                       UUID PRIMARY KEY,
    user_id                  UUID          NOT NULL REFERENCES users (id),
    type_label               VARCHAR(60)   NOT NULL,
    value_type               VARCHAR(12)   NOT NULL CHECK (value_type IN ('FIXED', 'PERCENTAGE')),
    fixed_amount             NUMERIC(19,2),
    percentage               NUMERIC(7,4),
    target_kind              VARCHAR(20)   NOT NULL CHECK (target_kind IN ('EXTERNAL_ACCOUNT', 'PAYSPLIT_PORTFOLIO')),
    institution_code         VARCHAR(10),
    account_number_encrypted VARCHAR(255),
    account_hash             VARCHAR(64),
    account_last4            VARCHAR(4),
    account_name             VARCHAR(120),
    portfolio_id             UUID REFERENCES portfolios (id),
    priority                 INTEGER       NOT NULL DEFAULT 100,
    status                   VARCHAR(10)   NOT NULL CHECK (status IN ('ACTIVE', 'INACTIVE')),
    created_at               TIMESTAMPTZ   NOT NULL,
    updated_at               TIMESTAMPTZ   NOT NULL,
    version                  BIGINT        NOT NULL,
    -- exactly one value, matching the value type, and positive
    CONSTRAINT ck_destination_value CHECK (
        (value_type = 'FIXED' AND fixed_amount IS NOT NULL AND percentage IS NULL AND fixed_amount > 0)
     OR (value_type = 'PERCENTAGE' AND percentage IS NOT NULL AND fixed_amount IS NULL
         AND percentage > 0 AND percentage <= 100)),
    -- exactly one target
    CONSTRAINT ck_destination_target CHECK (
        (target_kind = 'EXTERNAL_ACCOUNT' AND portfolio_id IS NULL AND institution_code IS NOT NULL
         AND account_number_encrypted IS NOT NULL AND account_hash IS NOT NULL AND account_last4 IS NOT NULL)
     OR (target_kind = 'PAYSPLIT_PORTFOLIO' AND portfolio_id IS NOT NULL AND account_number_encrypted IS NULL
         AND account_hash IS NULL AND institution_code IS NULL))
);
CREATE INDEX ix_destinations_user ON destinations (user_id, status);
-- one destination per external account per user (the hash is a keyed blind index of bank code + number)
CREATE UNIQUE INDEX uq_destination_external_account ON destinations (user_id, account_hash)
    WHERE target_kind = 'EXTERNAL_ACCOUNT';
