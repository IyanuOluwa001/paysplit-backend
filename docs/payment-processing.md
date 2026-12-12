# Payment processing

## Why this is careful

A successful HTTP response is not a successful transfer, and a timeout is not a failure. A database
rollback cannot undo a bank transfer. The design therefore assumes every provider call can end in three
ways: confirmed success, confirmed failure, or **unknown**.

## States

```
CREATED ──send──> PROCESSING ──> SUCCESSFUL ──(provider reversal)──> REVERSED
   ▲                  │  ├──> FAILED  (funds released; user may retry with a new reference)
   │                  │  ├──> PENDING ──status query──> SUCCESSFUL / FAILED
   │ temporary failure│  └──> UNKNOWN ──status query──> SUCCESSFUL / FAILED / NOT_FOUND→CREATED
   └──────────────────┘
```

Final states (`SUCCESSFUL`, `FAILED`, `REVERSED`) never move backwards. Late or out-of-order events are
ignored, except for a reversal of a successful payment.

The allocation mirrors the payment. The execution is `PROCESSING` while any allocation is open,
`COMPLETED` when all succeeded, `FAILED` when none did, and `PARTIALLY_COMPLETED` for a final mix.

## The three-step flow (`PaymentProcessor`)

1. **Transaction 1**: lock the payment, check that it still needs sending, write a `payment_attempts`
   row, mark it `PROCESSING`, commit.
2. **Call the provider** with the payment's reference (its idempotency key), outside any transaction.
3. **Transaction 2**: store the outcome on the attempt, post journals, update the payment, allocation
   and execution, and schedule follow-ups.

If the process dies between steps 1 and 3, the job's lease expires and the job runs again. It finds the
payment still `PROCESSING` and marks it `UNKNOWN`, then queries the provider instead of sending again.

## Retry rules

| Situation | Action |
| --- | --- |
| Confirmed temporary failure | Back to `CREATED`; the job retries with backoff (30 s, 2 min, 10 min, 30 min) using the **same reference** |
| Confirmed permanent failure | `FAILED`; reserved funds go back to spendable |
| Timeout, 5xx or unexpected error | `UNKNOWN`; schedule a status query; **never resend blindly** |
| Status query says PENDING or times out | Ask again later |
| Status query says NOT_FOUND | The provider never received it; resend with the **same reference** |
| Retries exhausted | Flag for manual review; funds **stay reserved** |
| User retries a confirmed failure | New generation means a **new reference**; funds reserved again |
| Destination deactivated before sending | Cancel; funds released; allocation `SKIPPED` |

## Idempotency at every layer

- One payment per allocation (unique `allocation_id`).
- One provider reference per payment generation (unique `idempotency_key`). The provider treats a
  repeated reference as the same transfer.
- Jobs are deduplicated by `dedup_key`; journals by `source_key`; webhooks by `(provider, event_id)`.

## Jobs (`scheduler`)

Rows in `scheduled_jobs`, written in the same transaction as the change that needs them. Workers claim
with `UPDATE ... WHERE id = (SELECT ... FOR UPDATE SKIP LOCKED LIMIT 1)`, set a 2-minute lease and run
the handler. They then complete the job, reschedule it with backoff, or mark it `DEAD`. Dead jobs are
visible at `GET /api/v1/admin/jobs?status=DEAD` and can be requeued. Because all state is in the
database, a restart (or Render waking a sleeping free service) just resumes.

## Webhooks

`POST /api/v1/webhooks/provider` with:

- `X-PaySplit-Timestamp`: epoch seconds, within 5 minutes;
- `X-PaySplit-Signature`: `sha256=` + hex HMAC-SHA256 of `timestamp + "." + rawBody` with
  `WEBHOOK_SECRET`, compared in constant time.

The event is stored once (unique `(provider, event_id)`), acknowledged with 202 and applied by a job.

## Reconciliation

- Every minute: payments `PENDING` or `UNKNOWN` for longer than 2 minutes get a status-query job.
- Daily at 02:00 Africa/Lagos: the trial balance is checked and the result recorded in the audit log.
- Both can be run on demand by an admin (`/api/v1/admin/reconciliation/run`, `/api/v1/admin/ledger/check`).

## Simulator scenarios

| Destination account | Behaviour |
| --- | --- |
| `0000000002` | Permanent failure |
| `0000000003` | Temporary failure, then success |
| `0000000004` | Pending, then success when queried |
| `0000000005` | Timeout, but it succeeded |
| `0000000006` | Timeout, and it failed |
| `0000000007` | Success; use the sandbox webhook endpoint with `times=2` for a duplicate callback |
| `0000000008` | Success; use the sandbox reverse endpoint for a later reversal |
| anything else | Success |
