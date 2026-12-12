# PaySplit Backend

PaySplit routes a user's incoming salary into several **destinations** (e.g. Savings, Family members Allowances, Investments, Emergency Funds, etc) according to rules the user sets, on every pay cycle, and keeps a double-entry record of every movement.

Routing Example:
• Salary 600,000
- 200,000 to Savings Portfolio,
- 100,000 to Moms Allowance
- 50,000 to Brothers Allowance and
- 10% to Investments Portfolio. 
Total Allocated: 410,000 and
Total Unallocated: 190,000

> Everything is simulated: no real money, bank, payment provider or KYC.
> See [Limitations](#limitations).

## Status

| Part | State |
| --- | --- |
| Split engine, auth, users, destinations, portfolios, ledger, income, executions, background jobs, payments, simulator, webhooks, reconciliation | Done, covered by tests |
| Unit tests (`mvn test`) | 18 passing |
| Integration tests against PostgreSQL (`mvn verify`) | 45 passing |
| CI (GitHub Actions) | Passing on `main`: unit and integration tests (`.github/workflows/ci.yml`) |
| Deployment (Render + Neon, Frankfurt) | Live: https://paysplit-backend-63v7.onrender.com ([Swagger UI](https://paysplit-backend-63v7.onrender.com/swagger-ui/index.html), [health](https://paysplit-backend-63v7.onrender.com/actuator/health)). The free instance sleeps when idle, so the first request can take a minute or more |

## Features

- Register, log in, 15-minute JWT access tokens, rotating refresh tokens with reuse detection.
- Simulated identity verification by an admin. Income is accepted only for verified users.
- Destinations: a label (e.g. *Emergency*), a **value type** picked first (cash `FIXED` or `PERCENTAGE` of
  gross), a value, and a **target** (an external bank account or a PaySplit portfolio).
- Bank account numbers encrypted at rest (AES-256-GCM), duplicates detected through a keyed blind index,
  only ever returned masked (`******1234`).
- A pure split engine: percentages of gross, rounded **down** to the kobo. Over-allocation allocates
  **nothing** and the income is marked `ALLOCATION_BLOCKED` until the user adjusts and retries.
- Executions with immutable rule snapshots, so later edits never change history.
- Double-entry ledger. Journals are immutable, balanced (enforced by the database at commit) and posted
  once per business event. Balances never go negative.
- Background job queue in PostgreSQL (transactional outbox, leases, `FOR UPDATE SKIP LOCKED`, retries
  with backoff, dead letters).
- External payments through a simulated provider. The provider is never called inside a database
  transaction. Timeouts become `UNKNOWN` and are resolved by asking the provider, never by blindly
  resending.
- Signed provider webhooks (HMAC-SHA256, 5-minute window, replay protection) and a reconciliation sweep.
- Audit log, Problem Details errors with correlation ids, pagination, `Idempotency-Key` support,
  rate-limited auth endpoints, strict CORS, OpenAPI/Swagger UI.

## Stack

Java 21, Spring Boot 4.1.3 (Web MVC, Security with OAuth2 resource server JWT, Data JPA, Validation,
Actuator), PostgreSQL, Flyway, springdoc-openapi 3.2.1, JUnit 5, Testcontainers, Docker, GitHub Actions.
Why each was chosen: [docs/tool-choices.md](docs/tool-choices.md).

## Architecture

A modular monolith: one Spring Boot application and one PostgreSQL database. Modules live under
`com.paysplit` (`auth`, `user`, `destination`, `income`, `splitengine`, `execution`, `payment`, `ledger`,
`scheduler`, `audit`, `config`, `common`) and talk through services. Details:
[docs/architecture.md](docs/architecture.md).

```
salary (sandbox) ──> income ──> split engine ──> execution + allocations
                       │                             │
                       ▼                             ├─ portfolio: ledger journal (instant)
                    ledger  <────────────────────────┤
                       ▲                             └─ external: reserve funds + job
                       │                                             │
                    payments <── worker (jobs) <────────────────────┘
                       │  ▲
                       ▼  │ webhooks / status queries
                  simulated provider
```

## Approach

1. **Decide the money rules first.** Rounding, over-allocation, reserved funds and immutability were
   fixed before code, because they are hard to change later.
2. **One database transaction per business event.** A salary arrival inserts the income, posts the
   ledger journal, runs the split and queues the payment jobs in one commit. All of it happens, or
   none of it does.
3. **Keep the payment provider outside the database.** Provider calls run outside transactions, each
   call carries an idempotency key, and an unknown result is queried, never resent.
4. **Snapshot the rules.** Every execution stores a copy of the rules it used, so editing a
   destination later never rewrites history.
5. **Test against real PostgreSQL.** Integration tests use Testcontainers, because constraints,
   triggers and `FOR UPDATE SKIP LOCKED` only exist in PostgreSQL.
6. **Build in small phases.** Each part was written, tested and committed in order: auth,
   destinations, ledger, income, executions, payments, jobs, then hardening.
7. **Deploy early.** The Docker image runs the same locally and on Render, so a thin deployment went
   live early and was redeployed after each phase.

## Setup and run

Requirements: JDK 21 and Docker. Maven is not needed: the wrapper (`mvnw`) downloads it.

1. Clone the repo and enter the folder:
   ```bash
   git clone https://github.com/IyanuOluwa001/paysplit-backend.git
   cd paysplit-backend
   ```
2. Create the environment file:
   ```bash
   cp .env.example .env
   ```
3. Fill these values in `.env`:

   | Variable | What it is |
   | --- | --- |
   | `DB_PASSWORD` | Password for the local PostgreSQL user |
   | `JWT_SECRET` | HS256 signing secret, at least 32 bytes |
   | `ACCOUNT_ENCRYPTION_KEY` | Base64 of exactly 32 random bytes (AES-256-GCM key) |
   | `WEBHOOK_SECRET` | HMAC-SHA256 secret for provider webhooks |
   | `ADMIN_EMAIL`, `ADMIN_PASSWORD` | First admin account, created once on startup |
   | `SANDBOX_ENABLED=true` | Turns on the simulated salary and simulator endpoints |

   Generate the secrets:
   ```bash
   openssl rand -base64 48   # JWT_SECRET
   openssl rand -base64 32   # ACCOUNT_ENCRYPTION_KEY
   openssl rand -hex 32      # WEBHOOK_SECRET
   ```
4. Start the app and the database:
   ```bash
   docker compose up --build
   ```
5. Check that it is up:
   ```bash
   curl http://localhost:8080/actuator/health   # {"groups":["liveness","readiness"],"status":"UP"}
   ```

- Swagger UI: http://localhost:8080/swagger-ui.html
- OpenAPI JSON: http://localhost:8080/v3/api-docs

Flyway applies the migrations at startup. To run without Docker, point `DB_URL`, `DB_USERNAME` and
`DB_PASSWORD` at any PostgreSQL 16+ database and run `./mvnw spring-boot:run` (`mvnw.cmd` on Windows).

## Test

```bash
./mvnw test      # unit tests, no Docker needed
./mvnw verify    # unit + integration tests; needs Docker (Testcontainers starts PostgreSQL)
```

On Windows use `mvnw.cmd`. The integration tests never use H2: constraints, triggers, `ON CONFLICT` and
`SKIP LOCKED` are PostgreSQL behaviour.

## Try the main flow

See [docs/api-examples.md](docs/api-examples.md) for curl commands, or import
`postman/paysplit-collection.json`. In short:

1. `POST /api/v1/auth/register`, then the admin approves with `PATCH /api/v1/admin/users/{id}/verification`.
2. `POST /api/v1/auth/login` returns tokens.
3. `POST /api/v1/portfolios` and `POST /api/v1/destinations` (four destinations).
4. Admin: `POST /api/v1/sandbox/income-events` with 600,000. The response is 202 with the execution id.
5. `GET /api/v1/executions/{id}` and `GET /api/v1/balances` show 410,000 allocated and 190,000 spendable.
6. The worker sends the payments within seconds. Admins can also call `POST /api/v1/admin/worker/run`.

Simulator test accounts (destination account number): `0000000002` permanent failure, `0000000003`
temporary failure, `0000000004` pending, `0000000005` and `0000000006` timeouts, `0000000008` later
reversal. Anything else succeeds.

## Deploy

Render (Docker web service, free tier) with a Neon PostgreSQL database. Step by step:
[fromHere.md](fromHere.md). Environment variables: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`,
`JWT_SECRET`, `ACCOUNT_ENCRYPTION_KEY`, `WEBHOOK_SECRET`, `SANDBOX_ENABLED`, `ADMIN_EMAIL`,
`ADMIN_PASSWORD`, `CORS_ALLOWED_ORIGINS`. Health check path: `/actuator/health`.

## Documentation

| Topic | File |
| --- | --- |
| Tools and the delivery workflow | [ToolChoiceandWorkflow.md](ToolChoiceandWorkflow.md) |
| Modules and key decisions | [docs/architecture.md](docs/architecture.md) |
| Tables, relationships, constraints | [docs/database-design.md](docs/database-design.md) |
| Ledger accounts and journals | [docs/ledger-accounting.md](docs/ledger-accounting.md) |
| Payment states, retries, idempotency, reconciliation | [docs/payment-processing.md](docs/payment-processing.md) |
| Security | [docs/security.md](docs/security.md) |
| curl examples | [docs/api-examples.md](docs/api-examples.md) |
| Tools and why | [docs/tool-choices.md](docs/tool-choices.md) |
| Demo walkthrough | [docs/demo-script.md](docs/demo-script.md) |

## Limitations

This is an educational sandbox, not a payment service. Real operation would need:

- a licensed payment partner or CBN authorisation;
- real KYC/AML checks instead of an admin approval flag;
- compliance with the Nigeria Data Protection Act 2023 (lawful basis, retention, data subject rights);
- a key management service for encryption keys and secrets, plus key rotation;
- a shared rate-limit store when running more than one instance (the current limiter is in memory);
- an independent security assessment.

v1 also has no withdrawals from portfolios, no interest, no fees and NGN only.

## Future work

Recurring pay-cycle scheduler, withdrawals from portfolios, notifications, an admin console for
manual-review payments, and multi-instance rate limiting.
