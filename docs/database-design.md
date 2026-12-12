# Database design

PostgreSQL, schema managed by Flyway (`src/main/resources/db/migration`, V1 to V7). Hibernate only
validates (`ddl-auto: validate`). Applied migrations are never edited: changes go in a new migration.

Money is `NUMERIC(19,2)`, percentages are `NUMERIC(7,4)`, ids are UUIDs and timestamps are `TIMESTAMPTZ` (UTC).

## Tables

| Table | Purpose | Key constraints |
| --- | --- | --- |
| `users` | Accounts | unique `normalized_email`, unique `virtual_account_number`, role/status/verification checks, `version` |
| `refresh_tokens` | SHA-256 hashes of refresh tokens, grouped by family | unique `token_hash` |
| `audit_logs` | Who did what | trigger rejects UPDATE/DELETE |
| `idempotency_keys` | `Idempotency-Key` results | unique `(user_id, scope, idem_key)` |
| `portfolios` | Named pots | unique `(user_id, name)` |
| `destinations` | Split rules | exactly one value matching `value_type`, positive, percentage ≤ 100; exactly one target; partial unique `(user_id, account_hash)` for external accounts |
| `ledger_accounts` | System, spendable, reserved, portfolio accounts | `CHECK (allow_negative OR balance >= 0)`; one spendable/reserved per user, one per portfolio |
| `ledger_transactions` | Journals | unique `source_key`; immutable (trigger) |
| `ledger_entries` | Debit/credit lines | `amount > 0`; immutable (trigger); deferred constraint trigger checks ≥ 2 entries, one currency, debits = credits at commit |
| `income_events` | Simulated salaries | unique `(source, external_reference)`, `amount > 0`, NGN only |
| `split_executions` | One per income | unique `income_event_id`; `income = allocated + unallocated`, `unallocated >= 0` |
| `execution_rule_snapshots` | Frozen destinations | immutable (trigger) |
| `allocations` | Shares of an execution | unique `snapshot_id`; amount 0 only when `SKIPPED` |
| `scheduled_jobs` | Job queue | unique `dedup_key`; partial indexes for ready and leased jobs |
| `payments` | External transfers | unique `allocation_id` (one payment per allocation), unique `idempotency_key` |
| `payment_attempts` | Every provider call | unique `(payment_id, attempt_no)` |
| `webhook_events` | Provider callbacks | unique `(provider, event_id)` (replay protection) |

## Relationships

```
users 1─* refresh_tokens
users 1─* portfolios 1─1 ledger_accounts(PORTFOLIO)
users 1─* destinations *─0..1 portfolios
users 1─2 ledger_accounts(SPENDABLE, RESERVED)
users 1─* income_events 1─0..1 split_executions 1─* execution_rule_snapshots 1─0..1 allocations 1─0..1 payments 1─* payment_attempts
ledger_transactions 1─* ledger_entries *─1 ledger_accounts
```

## Concurrency techniques used

- **Unique constraints plus `ON CONFLICT DO NOTHING`** for idempotent inserts (income, journals, jobs,
  webhooks, idempotency keys). A concurrent duplicate waits on the index, then inserts nothing.
- **Pessimistic row locks** (`SELECT ... FOR UPDATE`) on ledger accounts (in id order), payments,
  executions, income events and the user row (to serialise destination changes against splits).
- **Optimistic locking** (`@Version`) on mutable entities, as a second line of defence.
- **`FOR UPDATE SKIP LOCKED`** for claiming jobs.
