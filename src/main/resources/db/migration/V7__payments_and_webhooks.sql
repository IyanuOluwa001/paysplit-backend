-- Phase 7: payments to external accounts, their attempts, and provider webhooks.
CREATE TABLE payments (
    id                 UUID PRIMARY KEY,
    allocation_id      UUID          NOT NULL REFERENCES allocations (id),
    execution_id       UUID          NOT NULL REFERENCES split_executions (id),
    user_id            UUID          NOT NULL REFERENCES users (id),
    destination_id     UUID          NOT NULL,
    amount             NUMERIC(19,2) NOT NULL CHECK (amount > 0),
    currency           VARCHAR(3)       NOT NULL,
    status             VARCHAR(12)   NOT NULL CHECK (status IN ('CREATED', 'PENDING', 'PROCESSING', 'SUCCESSFUL',
                                                                'FAILED', 'UNKNOWN', 'REVERSED')),
    -- the reference sent to the provider; it is the provider-side idempotency key and only changes
    -- after a confirmed terminal failure (generation is bumped then)
    idempotency_key    VARCHAR(80)   NOT NULL,
    generation         INTEGER       NOT NULL DEFAULT 1,
    attempt_count      INTEGER       NOT NULL DEFAULT 0,
    failure_code       VARCHAR(60),
    failure_reason     VARCHAR(255),
    manual_review      BOOLEAN       NOT NULL DEFAULT FALSE,
    last_checked_at    TIMESTAMPTZ,
    completed_at       TIMESTAMPTZ,
    created_at         TIMESTAMPTZ   NOT NULL,
    updated_at         TIMESTAMPTZ   NOT NULL,
    version            BIGINT        NOT NULL,
    CONSTRAINT uq_payment_allocation UNIQUE (allocation_id),
    CONSTRAINT uq_payment_idempotency_key UNIQUE (idempotency_key)
);
CREATE INDEX ix_payments_user ON payments (user_id, created_at);
CREATE INDEX ix_payments_open ON payments (status, updated_at) WHERE status IN ('PENDING', 'UNKNOWN', 'PROCESSING');

CREATE TABLE payment_attempts (
    id              UUID PRIMARY KEY,
    payment_id      UUID         NOT NULL REFERENCES payments (id),
    attempt_no      INTEGER      NOT NULL,
    kind            VARCHAR(12)  NOT NULL CHECK (kind IN ('INITIATE', 'STATUS_QUERY')),
    idempotency_key VARCHAR(80)  NOT NULL,
    outcome         VARCHAR(20),
    provider_status VARCHAR(40),
    error           VARCHAR(255),
    started_at      TIMESTAMPTZ  NOT NULL,
    finished_at     TIMESTAMPTZ,
    CONSTRAINT uq_payment_attempt_no UNIQUE (payment_id, attempt_no)
);

CREATE TABLE webhook_events (
    id           UUID PRIMARY KEY,
    provider     VARCHAR(40)  NOT NULL,
    event_id     VARCHAR(100) NOT NULL,
    event_type   VARCHAR(40)  NOT NULL,
    reference    VARCHAR(80)  NOT NULL,
    payload      TEXT         NOT NULL,
    status       VARCHAR(12)  NOT NULL CHECK (status IN ('RECEIVED', 'PROCESSED', 'IGNORED')),
    note         VARCHAR(255),
    received_at  TIMESTAMPTZ  NOT NULL,
    processed_at TIMESTAMPTZ,
    -- replay protection: the same provider event is stored once
    CONSTRAINT uq_webhook_provider_event UNIQUE (provider, event_id)
);
