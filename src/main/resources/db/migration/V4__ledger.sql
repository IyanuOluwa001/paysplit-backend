-- Phase 4: double-entry ledger.
-- balance is a cached "credits minus debits" figure kept in step with entries under a row lock.
-- Accounts that represent money held for a user may never go negative (allow_negative = false).
CREATE TABLE ledger_accounts (
    id             UUID PRIMARY KEY,
    type           VARCHAR(40)   NOT NULL CHECK (type IN ('SIMULATED_INCOME_CLEARING', 'EXTERNAL_DESTINATION_CLEARING',
                                                         'SPENDABLE', 'RESERVED', 'PORTFOLIO')),
    user_id        UUID REFERENCES users (id),
    portfolio_id   UUID REFERENCES portfolios (id),
    currency       VARCHAR(3)       NOT NULL DEFAULT 'NGN',
    balance        NUMERIC(19,2) NOT NULL DEFAULT 0,
    allow_negative BOOLEAN       NOT NULL,
    created_at     TIMESTAMPTZ   NOT NULL,
    version        BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_ledger_balance_non_negative CHECK (allow_negative OR balance >= 0),
    CONSTRAINT ck_ledger_owner CHECK (
        (type IN ('SIMULATED_INCOME_CLEARING', 'EXTERNAL_DESTINATION_CLEARING') AND user_id IS NULL AND portfolio_id IS NULL)
     OR (type IN ('SPENDABLE', 'RESERVED') AND user_id IS NOT NULL AND portfolio_id IS NULL)
     OR (type = 'PORTFOLIO' AND user_id IS NOT NULL AND portfolio_id IS NOT NULL))
);
CREATE UNIQUE INDEX uq_ledger_user_account ON ledger_accounts (user_id, type) WHERE type IN ('SPENDABLE', 'RESERVED');
CREATE UNIQUE INDEX uq_ledger_portfolio_account ON ledger_accounts (portfolio_id) WHERE type = 'PORTFOLIO';
CREATE UNIQUE INDEX uq_ledger_system_account ON ledger_accounts (type)
    WHERE type IN ('SIMULATED_INCOME_CLEARING', 'EXTERNAL_DESTINATION_CLEARING');

INSERT INTO ledger_accounts (id, type, allow_negative, created_at) VALUES
    ('00000000-0000-0000-0000-000000000001', 'SIMULATED_INCOME_CLEARING', TRUE, now()),
    ('00000000-0000-0000-0000-000000000002', 'EXTERNAL_DESTINATION_CLEARING', TRUE, now());

-- source_key is the business identity of the journal (e.g. INCOME:<id>). Unique, so the same
-- event can never be posted twice, even by two concurrent requests.
CREATE TABLE ledger_transactions (
    id          UUID PRIMARY KEY,
    source_key  VARCHAR(120) NOT NULL,
    type        VARCHAR(40)  NOT NULL,
    user_id     UUID,
    description VARCHAR(255),
    reverses_id UUID REFERENCES ledger_transactions (id),
    posted_at   TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_ledger_transaction_source UNIQUE (source_key)
);
CREATE INDEX ix_ledger_transactions_user ON ledger_transactions (user_id, posted_at);

CREATE TABLE ledger_entries (
    id             UUID PRIMARY KEY,
    transaction_id UUID          NOT NULL REFERENCES ledger_transactions (id),
    account_id     UUID          NOT NULL REFERENCES ledger_accounts (id),
    direction      VARCHAR(6)    NOT NULL CHECK (direction IN ('DEBIT', 'CREDIT')),
    amount         NUMERIC(19,2) NOT NULL CHECK (amount > 0),
    currency       VARCHAR(3)       NOT NULL,
    created_at     TIMESTAMPTZ   NOT NULL
);
CREATE INDEX ix_ledger_entries_transaction ON ledger_entries (transaction_id);
CREATE INDEX ix_ledger_entries_account ON ledger_entries (account_id, created_at);

-- Posted journals are immutable: corrections are new reversing journals.
CREATE TRIGGER ledger_transactions_immutable
    BEFORE UPDATE OR DELETE ON ledger_transactions
    FOR EACH ROW EXECUTE FUNCTION reject_modification();
CREATE TRIGGER ledger_entries_immutable
    BEFORE UPDATE OR DELETE ON ledger_entries
    FOR EACH ROW EXECUTE FUNCTION reject_modification();

-- Checked at COMMIT (deferred), after all entries of the journal exist:
-- at least two entries, one currency, debits equal credits.
CREATE FUNCTION check_journal_balanced() RETURNS trigger AS $$
DECLARE
    debits  NUMERIC(19,2);
    credits NUMERIC(19,2);
    entries INTEGER;
    currencies INTEGER;
BEGIN
    SELECT COALESCE(SUM(CASE WHEN direction = 'DEBIT' THEN amount END), 0),
           COALESCE(SUM(CASE WHEN direction = 'CREDIT' THEN amount END), 0),
           COUNT(*), COUNT(DISTINCT currency)
      INTO debits, credits, entries, currencies
      FROM ledger_entries WHERE transaction_id = NEW.transaction_id;
    IF entries < 2 OR currencies <> 1 OR debits <> credits THEN
        RAISE EXCEPTION 'Journal % is unbalanced (entries %, debits %, credits %, currencies %)',
            NEW.transaction_id, entries, debits, credits, currencies
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE CONSTRAINT TRIGGER ledger_entries_balanced
    AFTER INSERT ON ledger_entries
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION check_journal_balanced();
