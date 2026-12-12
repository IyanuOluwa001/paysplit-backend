-- Append-only audit trail.
CREATE TABLE audit_logs (
    id             UUID PRIMARY KEY,
    occurred_at    TIMESTAMPTZ  NOT NULL,
    actor_user_id  UUID,
    action         VARCHAR(60)  NOT NULL,
    entity_type    VARCHAR(40),
    entity_id      VARCHAR(64),
    correlation_id VARCHAR(64),
    details        TEXT
);
CREATE INDEX ix_audit_logs_actor ON audit_logs (actor_user_id, occurred_at);
CREATE INDEX ix_audit_logs_entity ON audit_logs (entity_type, entity_id);

CREATE FUNCTION reject_modification() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION '% is append-only: % is not allowed', TG_TABLE_NAME, TG_OP
        USING ERRCODE = 'integrity_constraint_violation';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER audit_logs_append_only
    BEFORE UPDATE OR DELETE ON audit_logs
    FOR EACH ROW EXECUTE FUNCTION reject_modification();

-- Idempotency-Key header support: one stored result per (user, scope, key).
CREATE TABLE idempotency_keys (
    id           UUID PRIMARY KEY,
    user_id      UUID         NOT NULL,
    scope        VARCHAR(60)  NOT NULL,
    idem_key     VARCHAR(100) NOT NULL,
    request_hash VARCHAR(64)  NOT NULL,
    resource_id  UUID,
    created_at   TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_idempotency UNIQUE (user_id, scope, idem_key)
);
