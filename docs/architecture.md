# Architecture

## Shape

A **modular monolith**: one Spring Boot application, one PostgreSQL database. No message broker, no cache,
no microservices. For one developer, one free-tier instance and strong consistency needs around money, one
process with one ACID database is simpler and safer than distributed parts.

## Modules (`com.paysplit`)

| Module | Responsibility |
| --- | --- |
| `splitengine` | Pure Java split calculation. No Spring, no database, no clock. |
| `auth` | Register, login, JWT access tokens, refresh token rotation, rate limiting, admin bootstrap. |
| `user` | Profile, simulated identity verification (admin), virtual account numbers. |
| `destination` | Destinations, portfolios, account-number encryption, preview. |
| `income` | Simulated salary intake (sandbox), idempotency, allocation retry. |
| `execution` | Executions, frozen rule snapshots, allocations, execution status. |
| `ledger` | Double-entry accounts, journals, balances, trial balance. |
| `payment` | Payment provider boundary, simulator, three-step processing, webhooks, reconciliation. |
| `scheduler` | PostgreSQL job queue and worker. |
| `audit` | Append-only audit trail. |
| `config`, `common` | Security, JWT, OpenAPI, errors, correlation ids, paging, idempotency keys. |

Each module has `controller`, `service`, `repository`, `dto` and `entity` packages. Controllers are thin;
business rules are in services; API responses are DTOs, never JPA entities. Modules call each other's
services, not each other's repositories. To avoid dependency cycles, `execution` exposes a small
`ExecutionStatusService` that payments call, and payments expose a `PaymentCreator` that executions call.

## Key decisions

| Decision | Why |
| --- | --- |
| Percentages are of **gross** income | Predictable for users; independent of rule order. |
| Percentages round **down** to the kobo | Half-up could allocate more than was received. |
| Over-allocation allocates **nothing** | Silent scaling or dropping rules would move money the user did not ask for. |
| Rules are snapshotted per execution | History never changes when destinations are edited. |
| Ledger balance cached on the account row, updated under a row lock | Fast balance reads and a database `CHECK` that spendable never goes negative. |
| Locks are taken in id order | Two postings touching the same accounts queue instead of deadlocking. |
| Job queue in PostgreSQL | The job is committed atomically with the business change (outbox); no extra infrastructure. |
| Provider called outside transactions | A rollback cannot undo a bank transfer, and a slow provider must not hold locks. |
| Unknown outcome is queried, not resent | Resending after a timeout risks paying twice. |
| `Clock` injected everywhere | Tests can jump forward to exercise backoff and lease expiry. |

## Request flow: a salary arrives

One database transaction does all of the following:

1. Insert the income event (`ON CONFLICT DO NOTHING` on `(source, external_reference)`).
2. Post the income journal (income clearing to user spendable).
3. Lock the user row and read every destination. Destination edits take the same lock, so the rules
   are consistent.
4. Run the split engine.
5. Create the execution, one snapshot per destination considered, and the allocations. Portfolio
   allocations get an instant journal. External allocations reserve funds, create a payment and enqueue
   a `PAYMENT_SUBMIT` job.

The worker then sends each payment in its own short transactions (see
[payment-processing.md](payment-processing.md)).
