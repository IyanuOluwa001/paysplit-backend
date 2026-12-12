-- Phase 6: transactional outbox / job queue. A job row is written in the same transaction as the
-- business change that needs it, so either both exist or neither does.
CREATE TABLE scheduled_jobs (
    id              UUID PRIMARY KEY,
    type            VARCHAR(40)  NOT NULL,
    aggregate_id    UUID         NOT NULL,
    dedup_key       VARCHAR(150) NOT NULL,
    status          VARCHAR(12)  NOT NULL CHECK (status IN ('READY', 'PROCESSING', 'COMPLETED', 'DEAD')),
    attempts        INTEGER      NOT NULL DEFAULT 0,
    max_attempts    INTEGER      NOT NULL,
    next_attempt_at TIMESTAMPTZ  NOT NULL,
    locked_by       VARCHAR(100),
    locked_until    TIMESTAMPTZ,
    last_error      VARCHAR(1000),
    created_at      TIMESTAMPTZ  NOT NULL,
    updated_at      TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_scheduled_jobs_dedup UNIQUE (dedup_key)
);
-- the worker's claim query scans only runnable rows
CREATE INDEX ix_scheduled_jobs_ready ON scheduled_jobs (next_attempt_at) WHERE status = 'READY';
CREATE INDEX ix_scheduled_jobs_leased ON scheduled_jobs (locked_until) WHERE status = 'PROCESSING';
