-- Phase 5: income events, split executions, rule snapshots, allocations.
CREATE TABLE income_events (
    id                 UUID PRIMARY KEY,
    user_id            UUID          NOT NULL REFERENCES users (id),
    source             VARCHAR(40)   NOT NULL,
    external_reference VARCHAR(100)  NOT NULL,
    amount             NUMERIC(19,2) NOT NULL CHECK (amount > 0),
    currency           VARCHAR(3)       NOT NULL CHECK (currency = 'NGN'),
    status             VARCHAR(30)   NOT NULL CHECK (status IN ('RECEIVED', 'ALLOCATED', 'ALLOCATION_BLOCKED', 'NO_DESTINATIONS')),
    status_reason      VARCHAR(255),
    received_at        TIMESTAMPTZ   NOT NULL,
    updated_at         TIMESTAMPTZ   NOT NULL,
    version            BIGINT        NOT NULL,
    -- idempotency: the same salary notification can only ever create one event
    CONSTRAINT uq_income_source_reference UNIQUE (source, external_reference)
);
CREATE INDEX ix_income_events_user ON income_events (user_id, received_at);

CREATE TABLE split_executions (
    id              UUID PRIMARY KEY,
    income_event_id UUID          NOT NULL REFERENCES income_events (id),
    user_id         UUID          NOT NULL REFERENCES users (id),
    status          VARCHAR(25)   NOT NULL CHECK (status IN ('CREATED', 'PROCESSING', 'COMPLETED', 'PARTIALLY_COMPLETED', 'FAILED')),
    income_amount   NUMERIC(19,2) NOT NULL,
    total_allocated NUMERIC(19,2) NOT NULL,
    unallocated     NUMERIC(19,2) NOT NULL,
    created_at      TIMESTAMPTZ   NOT NULL,
    updated_at      TIMESTAMPTZ   NOT NULL,
    version         BIGINT        NOT NULL,
    CONSTRAINT uq_execution_per_income UNIQUE (income_event_id),
    CONSTRAINT ck_execution_conservation CHECK (income_amount = total_allocated + unallocated AND unallocated >= 0)
);
CREATE INDEX ix_split_executions_user ON split_executions (user_id, created_at);

-- Immutable copy of every destination considered, so later edits never change history.
CREATE TABLE execution_rule_snapshots (
    id                       UUID PRIMARY KEY,
    execution_id             UUID          NOT NULL REFERENCES split_executions (id),
    destination_id           UUID          NOT NULL,
    type_label               VARCHAR(60)   NOT NULL,
    value_type               VARCHAR(12)   NOT NULL,
    fixed_amount             NUMERIC(19,2),
    percentage               NUMERIC(7,4),
    target_kind              VARCHAR(20)   NOT NULL,
    portfolio_id             UUID,
    institution_code         VARCHAR(10),
    account_number_encrypted VARCHAR(255),
    account_last4            VARCHAR(4),
    account_name             VARCHAR(120),
    priority                 INTEGER       NOT NULL,
    included                 BOOLEAN       NOT NULL,
    exclusion_reason         VARCHAR(30),
    computed_amount          NUMERIC(19,2) NOT NULL,
    created_at               TIMESTAMPTZ   NOT NULL
);
CREATE INDEX ix_snapshots_execution ON execution_rule_snapshots (execution_id);
CREATE TRIGGER execution_rule_snapshots_immutable
    BEFORE UPDATE OR DELETE ON execution_rule_snapshots
    FOR EACH ROW EXECUTE FUNCTION reject_modification();

CREATE TABLE allocations (
    id             UUID PRIMARY KEY,
    execution_id   UUID          NOT NULL REFERENCES split_executions (id),
    user_id        UUID          NOT NULL REFERENCES users (id),
    snapshot_id    UUID          NOT NULL REFERENCES execution_rule_snapshots (id),
    destination_id UUID          NOT NULL,
    target_kind    VARCHAR(20)   NOT NULL,
    portfolio_id   UUID,
    amount         NUMERIC(19,2) NOT NULL CHECK (amount >= 0),
    currency       VARCHAR(3)       NOT NULL,
    status         VARCHAR(12)   NOT NULL CHECK (status IN ('CREATED', 'PENDING', 'PROCESSING', 'SUCCESSFUL', 'FAILED',
                                                            'UNKNOWN', 'REVERSED', 'SKIPPED')),
    status_reason  VARCHAR(255),
    created_at     TIMESTAMPTZ   NOT NULL,
    updated_at     TIMESTAMPTZ   NOT NULL,
    version        BIGINT        NOT NULL,
    CONSTRAINT uq_allocation_snapshot UNIQUE (snapshot_id),
    CONSTRAINT ck_skipped_zero CHECK (amount > 0 OR status = 'SKIPPED')
);
CREATE INDEX ix_allocations_execution ON allocations (execution_id);
