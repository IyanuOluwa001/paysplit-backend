# fromHere.md: PaySplit, start to finish

Last updated: 12 December 2026. Repo: https://github.com/IyanuOluwa001/paysplit

Use this file as the single source of truth for what is decided, what is done and what is left.
Tick boxes as you go. Never tick a box for something you have not run and seen pass.

---

## 1. The product in one paragraph

PaySplit automatically routes a user's incoming salary into several **destinations** (savings pots, family
members, investments) according to rules the user sets, every pay cycle, and keeps a clear record of every
movement. Example: salary 600,000 with 200,000 to savings, 100,000 to mother, 50,000 to brother and 10% to
one destination. Total allocated is 410,000 and 190,000 stays **spendable**.

You are building the **backend only**: a secure, documented, deployed API plus the engine behind it
(verification, split engine, money record, scheduling, payments), consumed by separate web and mobile clients.
Everything is **simulated**. No real money, no real bank, no real provider.

## 2. Assignment deliverables (all are required)

- [ ] Public GitHub repository with a clear README: setup, how to run, overview of approach. Also supplied as a ZIP.
- [x] Working deployment: a live API URL on a free host.
- [ ] OpenAPI specification, plus a Postman collection or curl examples.
- [ ] A full description / demo of the key flows working end to end (3 to 5 minute walkthrough).
- [ ] Tool-choice write-up: tools, sandboxes, platforms, languages, frameworks used, and why. Only list tools actually used.

## 3. Decisions already made (do not re-debate without a reason)

| Topic | Decision |
| --- | --- |
| Architecture | Modular monolith, one Spring Boot app, one PostgreSQL database. No microservices, Kafka, RabbitMQ or Redis |
| Stack | Java 21, **Spring Boot 4.1.3** (3.5 lost free security support on 30 June 2026), Maven, PostgreSQL, Spring Data JPA, Flyway, Spring Security with JWT, springdoc 3.2.1, JUnit 5, Mockito, Testcontainers, Docker, GitHub Actions |
| Hosting | **Render** for the app, **Neon** for PostgreSQL. Render's free database expires after 30 days, so do not use it |
| Money | `BigDecimal` only, never `float` or `double`. NGN, 2 decimals, `NUMERIC(19,2)`. Percentages `NUMERIC(7,4)` |
| Percentage basis | Percent of the **gross** verified income, not what is left after fixed amounts |
| Rounding | Percentages round **down** to the kobo (half-up can allocate more than was received) |
| Over-allocation | Allocate nothing. Salary stays spendable, income is marked `ALLOCATION_BLOCKED`, user adjusts destinations and triggers allocation again. Never scale or drop rules silently |
| Destinations | One object: **type** (user label, e.g. Emergency), **value type** (percentage or cash, picked first), **value**, **target** (external account or PaySplit portfolio). There is no default savings. Replaces separate beneficiary and rule resources: `/api/v1/destinations` |
| Portfolio | A named pot in the ledger. Instant, no provider call. v1 has no withdrawals and no interest |
| Salary location | Simulated PaySplit-managed virtual account. The client shows **total allocated** and **total spendable** (gross minus all allocations) |
| Reserved funds | Money for pending payments is reserved and not shown as spendable. A finally failed payment returns to spendable |
| Execution | Automatic when verified income arrives. Rules never change mid-execution (immutable snapshot). Deactivated destination's unsent payment is skipped and its funds released |
| Fees | None in v1 |
| Verification | Identity verification is simulated by an admin endpoint. Users can never mark their own income verified |
| Clients | Web and mobile, both use bearer tokens. CORS is configured for web |
| Scope limits | Educational sandbox. Document production limits: licensed provider or CBN authorisation, NDPA 2023 data protection, real KYC/AML |

## 4. Working rules (for you and for any AI assistant)

1. Work one phase at a time. Finish, test, commit, then move on.
2. Never claim tests pass or an endpoint works unless it was actually run. Paste real output.
3. Explain important concepts as you build (transactions, constraints, idempotency, locking). You are learning as you go.
4. No new dependency without a one-line reason.
5. Controllers stay thin. Business rules in services. External systems behind interfaces. DTOs, never JPA entities, in API responses.
6. Never put an external payment call inside a database transaction.
7. Never commit secrets. Never log tokens, passwords, keys or full account numbers.
8. A database rollback cannot undo an external payment. Design for that.
9. When using an AI assistant: give it this file plus the repo, and say "continue from the first unticked phase". Ask it for one terminal command at a time if you want to learn each step.

## 5. Current status (honest)

| Item | State |
| --- | --- |
| Status as of 12 December 2026 | (earlier entries in this table were wrong: the repo had no `src` folder) |
| Phases 1 to 7 and most of Phase 8 (code, migrations V1 to V7) | Done |
| `./mvnw verify` locally | Green: 18 unit tests + 45 integration tests against PostgreSQL (Testcontainers) |
| Smoke run of the packaged jar against PostgreSQL | Health UP, 600,000 split gave 410,000 allocated / 190,000 spendable, the scheduled worker settled all payments |
| Docs, Postman collection, `docs/openapi.json`, CI workflow, Dependabot, Maven wrapper | Written |
| Live deployment | https://paysplit-backend-63v7.onrender.com on Render + Neon (Frankfurt). Checked: health UP, Swagger UI and OpenAPI load, protected endpoints return 401 without a token |
| Not done | Register, login and full split on the live URL, Postman run against the live URL, demo recording, ZIP, optional pay-cycle scheduler (needs owner decision) |
| Commits | Pushed to `main`; CI passed (18 unit + 45 integration tests) |
| GitHub repository | Public: https://github.com/IyanuOluwa001/paysplit-backend |

---

## 6. Start here: get the project onto GitHub and building

### 6.1 Push the code (do these one at a time)

1. Unzip `paysplit-backend.zip` to a folder, e.g. `C:\dev\paysplit-backend` or `~/dev/paysplit-backend`.
2. Open a terminal inside that folder.
3. `git init -b main`
4. `git add .`
5. `git status` (confirm there is **no** `.env` or `target/` in the list)
6. `git commit -m "Phase 1 foundation and split engine"`
7. `git remote add origin https://github.com/IyanuOluwa001/paysplit.git`
8. `git push -u origin main`

GitHub no longer accepts account passwords for pushes. When asked to sign in, use the browser sign-in prompt
from Git Credential Manager, GitHub CLI (`gh auth login`), or a personal access token as the password.
Then refresh the repo page: you should see files and a commit.

### 6.2 Read the first build result

1. In the repo, open the **Actions** tab and open the latest **CI** run.
2. Green means the project compiled and tests passed. Red means open the failed step and read the error.
3. Copy the first error and the lines around it. Send them to your assistant (or fix them yourself).
4. Fix, commit, push, repeat until green.

Likely first problems (Spring Boot 4 changed several package and artifact names): a wrong starter name, a
Testcontainers class import in `ApplicationIT`, or a springdoc compatibility message. These are normal.

### 6.3 Run it locally (optional but recommended)

Needs JDK 21, Maven 3.9+, Docker.

1. `cp .env.example .env` and set `DB_PASSWORD`.
2. `docker compose up --build`
3. `curl http://localhost:8080/actuator/health` should return status UP.
4. Open `http://localhost:8080/swagger-ui/index.html`.
5. `mvn test` (unit tests, no Docker) and `mvn verify` (also integration tests, needs Docker).

### 6.4 Phase 1 exit checklist

- [x] Repo is public and contains the code
- [x] CI is green on `main`
- [x] Health endpoint returns UP locally
- [x] `/api/v1/anything` is refused without a token (deny by default works). It returns 401, the correct code for a missing token; 403 is for an authenticated caller without the right role
- [x] First deployment spike (section 15, steps 1 to 6) shows the health URL live on Render

---

## 7. Remaining work: phase by phase

Each phase lists tasks, then acceptance criteria. Each phase ends with: tests run, docs updated, commit pushed.
Database tables are added with the module that needs them, using a new Flyway migration each time. Never edit
a migration that has been applied anywhere shared.

### Phase 2: Authentication and users

Concepts to learn: password hashing (BCrypt), JWT access vs refresh tokens, token rotation and reuse
detection, stateless security, why 404 beats 403 for other users' resources.

- [x] Migration `V1`: `users`, `refresh_tokens`
- [x] `User` entity: id (UUID), names, email, normalized email (unique), password hash, role (USER, ADMIN, SYSTEM), status, verification status, virtual account number (unique), timestamps, `@Version`
- [x] Register, login, refresh, logout; `GET` and `PATCH /users/me`
- [x] BCrypt password hashing; never store plaintext passwords or refresh tokens
- [x] JWT access token, 15 minutes, signed with a secret from an environment variable (use Spring Security's built-in resource-server JWT support rather than adding a JWT library)
- [x] Refresh token: random opaque value, stored only as a hash, rotated on every use, with token-family reuse detection that revokes the family
- [x] Rate limit login and register (Bucket4j is acceptable; note it is per-instance only)
- [x] Admin endpoint to approve or reject simulated identity verification
- [x] Replace the deny-all security config; keep health and docs public
- [x] Audit log entries for register, login success and failure, logout, verification change
- [x] Tests: validation, wrong password gives a generic error, expired and invalid JWT, refresh rotation, reuse detection, logout revokes, role restrictions, no password or token in logs or responses

Acceptance: a user can register, log in, call a protected endpoint, refresh, and log out; a revoked or reused
refresh token is refused; USER cannot call ADMIN endpoints.

### Phase 3: Destinations

Concepts: entity relationships, ownership enforcement, encryption at rest, blind index, optimistic locking.

- [x] Migration: `portfolios` (user-owned named pots) and `destinations`
- [x] Destination fields: id, user id, type label, value type (`FIXED` or `PERCENTAGE`), fixed amount or percentage (exactly one), target kind (`EXTERNAL_ACCOUNT` or `PAYSPLIT_PORTFOLIO`), institution code, encrypted account number, account hash, last 4 digits, account name, portfolio id, priority (ordering and reporting only), status, version
- [x] Constraints: exactly one of fixed amount or percentage; exactly one target; positive values; unique per user for the same external account
- [x] Encrypt account numbers with AES-GCM (key from environment). Keep a keyed hash for duplicate detection. Responses show masked numbers only (`******1234`)
- [x] CRUD, activate and deactivate. Every query filters by authenticated user id; other users' ids return 404
- [x] Validation at save time: total active percentages must not exceed 100 (fixed totals cannot be checked until income is known)
- [x] Preview endpoint: given a hypothetical salary, return the split without side effects (reuses the engine)
- [x] Tests: ownership (two-user tests), masking, encryption round trip, constraint violations, percentage total

Acceptance: user A can never read or change user B's destinations; account numbers are never stored or returned in plain form.

### Phase 4: Ledger

Concepts: double-entry bookkeeping, immutability, idempotent postings, row locking, deadlock avoidance.

- [x] Migration: `ledger_accounts`, `ledger_transactions`, `ledger_entries`; seed system accounts
- [x] Accounts: system `SIMULATED_INCOME_CLEARING`, `EXTERNAL_DESTINATION_CLEARING`; per user `SPENDABLE`, `RESERVED`; per portfolio `PORTFOLIO`
- [x] Rules: at least two entries per journal; positive amounts; one currency; debits equal credits; unique source identity per journal (prevents duplicate posting)
- [x] Posted journals are immutable: database trigger that rejects UPDATE and DELETE on journals and entries, plus tests proving it
- [x] Corrections are new reversing journals, never edits
- [x] Lock account rows in a fixed order while posting to prevent overspending and deadlocks
- [x] Journals needed:

| Event | Debit | Credit |
| --- | --- | --- |
| Income verified | Income clearing | User spendable |
| Reserve for external payment | User spendable | User reserved |
| Portfolio allocation (instant) | User spendable | Portfolio |
| Payment confirmed successful | User reserved | External destination clearing |
| Payment confirmed failed | User reserved | User spendable |
| Successful payment later reversed | External destination clearing | User spendable |

- [x] Balance queries: total allocated and total spendable for a user
- [x] Tests: balancing, duplicate source rejected, immutability trigger, no settlement journal before confirmation, reversal, concurrent postings

Acceptance: every journal balances; spendable never goes negative; duplicate posting is impossible.

### Phase 5: Income events and executions

Concepts: idempotency through unique constraints, snapshots, transaction boundaries, state machines.

- [x] Migration: `income_events`, `split_executions`, `execution_rule_snapshots`, `allocations`
- [x] Sandbox endpoint `POST /sandbox/income-events` restricted to ADMIN or SYSTEM and disabled unless the sandbox flag is on; returns `202 Accepted`
- [x] Validation: positive amount, NGN, verified user, known virtual account; unique `(source, external reference)` enforced by the database, duplicate returns the existing event
- [x] Verification step then ledger journal (income to spendable)
- [x] Load active destinations in **one consistent transaction** so old and new rules are never mixed
- [x] Call the split engine. On over-allocation: income becomes `ALLOCATION_BLOCKED`, no execution is created, salary stays spendable; `POST /income-events/{id}/allocate` retries after the user adjusts
- [x] One execution per income event (unique constraint). Store immutable snapshots of every considered rule, including exclusions with reasons (inactive destination, zero amount)
- [x] Portfolio allocations complete immediately with a journal. External allocations get reserved and create payments (Phase 7)
- [x] Zero-value shares: recorded, `SKIPPED`, no payment
- [x] Invariants enforced and tested: income = allocated + unallocated; allocation rows sum to execution total
- [x] Statuses (execution): `CREATED`, `PROCESSING`, `COMPLETED`, `PARTIALLY_COMPLETED`, `FAILED`. Allocation: `CREATED`, `PENDING`, `PROCESSING`, `SUCCESSFUL`, `FAILED`, `UNKNOWN`, `REVERSED`, `SKIPPED`
- [x] Endpoints: income list and detail; executions list, detail, allocations
- [x] Tests: the 600,000 worked example end to end, duplicate submission, concurrent duplicate submission (parallel threads), blocked then re-allocated, snapshot unchanged after editing destinations, unauthorised submission refused

Acceptance: submitting 600,000 creates one execution, four allocations, 410,000 allocated, 190,000 spendable; repeating the same reference creates nothing new.

### Phase 6: Background jobs

Concepts: transactional outbox, leases, `FOR UPDATE SKIP LOCKED`, retries with backoff, crash recovery.

- [x] Migration: `scheduled_jobs` (type, aggregate id, deduplication key unique, status, attempts, max attempts, next attempt time, locked by, locked at, last error)
- [x] Job row is written in the **same transaction** as the business change that needs it
- [x] Claim with `SELECT ... FOR UPDATE SKIP LOCKED LIMIT 1` in a short transaction; set worker id and lease expiry; expired leases are recoverable
- [x] Retry schedule: 30 s, 2 min, 10 min, 30 min, then `DEAD`; configurable
- [x] Job states: `READY`, `PROCESSING`, `COMPLETED`, `DEAD`
- [x] Worker can be switched off by configuration; dead jobs are visible to ADMIN
- [x] Render free services sleep after inactivity: jobs must resume from the database on wake-up
- [x] Tests: two workers never take one job, simulated crash then lease expiry then recovery, retry timing, dead-letter after max attempts, duplicate dedup key refused

Acceptance: killing the app mid-job loses nothing; restarting resumes it exactly once.

### Phase 7: Payments, provider simulator, reconciliation

Concepts: why a successful HTTP response is not a successful transfer; unknown outcomes; same reference for ambiguous retries.

- [x] Migration: `payments`, `payment_attempts`
- [x] `PaymentProvider` interface (`initiatePayment`, `reconcilePayment`); `SimulatedPaymentProvider` implementation
- [x] Simulator scenarios chosen by test account number: success, permanent failure, temporary failure, pending then success, timeout with success, timeout with failure, duplicate callback, later reversal
- [x] Payment states: `CREATED`, `PENDING`, `PROCESSING`, `SUCCESSFUL`, `FAILED`, `UNKNOWN`, `REVERSED`
- [x] Three-step flow, never holding a transaction across the call:
  1. Transaction 1: claim job, mark `PROCESSING`, write the attempt, commit
  2. Call the provider with a unique reference, **outside any transaction**
  3. Transaction 2: store the outcome, post journals, update statuses, recalculate execution status
- [x] Retry rules: confirmed temporary failure retries with backoff; permanent failure releases funds; timeout or 5xx becomes `UNKNOWN`, then query status, never blindly resend; same reference while uncertain; new reference only after a confirmed terminal failure; after the limit, mark for manual review and keep funds reserved
- [x] One payment per allocation (unique); unique idempotency key; payment amount and currency equal the allocation's
- [x] Execution status: `PROCESSING` while any payable allocation is open; `COMPLETED` when all succeeded; `PARTIALLY_COMPLETED` when all are final with a mix; `FAILED` when none succeeded
- [x] Provider webhook: HMAC-SHA256 over timestamp plus raw body, constant-time compare, 5 minute window, unique `(provider, event id)`, store then acknowledge quickly then process by job; ignore regressions of final states
- [x] Reconciliation job: finds overdue `PENDING` and `UNKNOWN` payments and queries the provider; daily check that ledger debits equal credits
- [x] Endpoints: payments list, detail, attempts; retry of a confirmed failure
- [x] Tests: each simulator scenario, duplicate job does not create a second transfer, timeout never causes a resend, webhook bad signature or replay refused, out-of-order events, ledger journals only on confirmed success

Acceptance: the end-to-end test from section 9 passes.

### Phase 8: API completion, audit and hardening

- [x] Pagination on every list endpoint; consistent response envelope; Problem Details errors with correlation IDs
- [x] `GET /transactions` history combining ledger and payment movements for the user
- [x] Audit log for sensitive financial operations (income received, execution created, payment outcomes, destination changes). Append-only
- [x] Swagger annotations: every endpoint described, examples included, bearer auth documented
- [x] Security review against OWASP API Top 10: ownership on every endpoint, mass-assignment protection (separate request DTOs), rate limits, payload size limits, strict CORS, actuator limited to health and info
- [x] Idempotency-Key header on duplicate-sensitive POSTs
- [x] Money serialised as JSON strings
- [x] Dependency vulnerability check in CI (Dependabot or an OWASP check)
- [ ] Optional, confirm with owner first: pay-cycle scheduler where an admin registers a recurring simulated salary and a job fires it each cycle (time zone Africa/Lagos)

### Phase 9: Quality assurance

- [x] Full financial scenario list passes (section 10)
- [x] Security tests pass (section 11)
- [x] Concurrency tests pass
- [x] `mvn verify` is green locally and in CI (18 unit + 45 integration tests)
- [ ] No known critical defect remains

---

## 8. Money rules the code must enforce (quick reference)

1. Total income = total allocated + unallocated, always.
2. Fixed amounts and incomes with more than 2 decimals are rejected, not rounded.
3. Percentages above 0 and at most 100, at most 4 decimals, total at most 100.
4. Percentage amount = gross income x percentage / 100, scale 2, round down.
5. Compare `BigDecimal` with `compareTo`, never `equals`.
6. Zero-value allocations are recorded and skipped, never paid.
7. Over-allocation allocates nothing.

## 9. The critical end-to-end acceptance test

A customer registers, logs in, creates destinations (savings pot, mother, brother, a 10% destination), the
trusted actor submits a 600,000 simulated salary, and the system returns one execution with four allocations,
410,000 allocated, 190,000 spendable. After the worker runs: every payment has a unique idempotency key, no
allocation has more than one payment, each successful payment has a balanced journal, resubmitting the same
income reference creates nothing new, and reprocessing a successful payment creates no second transfer.

## 10. Financial scenarios checklist

- [x] Fixed only
- [x] Percentage only
- [x] Mixed
- [x] No active destinations
- [x] Exact full allocation
- [x] Partial allocation with remainder
- [x] Over-allocation rejected
- [x] Percentage rounding
- [x] Negative and zero income rejected
- [x] Inactive destination handled
- [x] Snapshot unchanged after edits
- [x] Duplicate income submission
- [x] Concurrent income submission
- [x] Payment success, failure, timeout
- [x] Unknown outcome reconciled
- [x] Duplicate payment job
- [x] Worker restart
- [x] Ledger balances
- [x] Duplicate ledger posting refused
- [x] Reversal journal
- [x] No settlement journal before confirmation

## 11. Security checklist

- [x] BCrypt passwords; refresh tokens hashed; short-lived access tokens
- [x] Ownership enforced on every resource (404 for others')
- [x] Role-based access: USER, ADMIN, SYSTEM
- [x] Sandbox income endpoint restricted and switchable off
- [x] Webhook signature, timestamp and replay protection
- [x] Account numbers encrypted and masked
- [x] No secrets in code, logs or commits
- [ ] Rate limiting, input validation, safe errors, strict CORS, HTTPS in deployment
- [x] Audit logging of sensitive operations

---

## 12. Testing approach

| Level | Tools | Proves |
| --- | --- | --- |
| Unit | JUnit 5, Mockito | Engine, rounding, state transitions, retry decisions |
| Persistence | Testcontainers PostgreSQL | Migrations, constraints, locking, job claiming |
| API and security | MockMvc, Spring Security Test | Validation, roles, ownership |
| Concurrency | Parallel threads against a real database | One execution, one payment, no overspend |
| End to end | Section 9 scenario | The whole flow |

Do not substitute H2 for PostgreSQL. Run `mvn test` while coding and `mvn verify` before every push.

## 13. Documentation to keep current

- [x] `README.md` (overview, problem, features, stack, architecture, setup, run, test, docker, deploy, security, limitations, future work)
- [x] `docs/architecture.md` (modules, decisions)
- [x] `docs/database-design.md` (tables, relationships, constraints)
- [x] `docs/payment-processing.md` (states, retries, idempotency, reconciliation)
- [x] `docs/ledger-accounting.md` (accounts, journals)
- [x] `docs/security.md`
- [x] `docs/api-examples.md` (curl examples)
- [x] `docs/tool-choices.md` (only tools actually used)
- [x] `docs/demo-script.md`
- [x] `postman/paysplit-collection.json`

## 14. Package layout (keep these boundaries)

`com.paysplit`: `auth`, `user`, `destination`, `income`, `splitengine` (pure, no Spring or database),
`execution`, `payment`, `ledger`, `scheduler`, `audit`, `config`, `common`.
Inside each: `controller`, `service`, `repository`, `dto`, `entity`. Modules talk through services, not
each other's repositories.

---

## 15. Deployment (Render + Neon)

Do a thin deployment **early** (after Phase 1 is green), then redeploy after every phase.

1. Create a free Neon account and a PostgreSQL project. Copy the connection details.
2. Convert them to a JDBC URL: `jdbc:postgresql://HOST/DBNAME?sslmode=require`, plus username and password.
3. Create a Render account, then **New > Web Service**, connect the GitHub repo, runtime **Docker**.
4. Choose the free instance type.
5. Add environment variables in Render (never in code): `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, and later `JWT_SECRET`, `ACCOUNT_ENCRYPTION_KEY`, `WEBHOOK_SECRET`, `SANDBOX_ENABLED`.
6. Set the health check path to `/actuator/health`. Deploy and open `https://YOUR-SERVICE.onrender.com/actuator/health`.
7. Know the free-tier limits: 512 MB RAM, 0.1 CPU, sleeps after 15 idle minutes and takes about a minute to wake, so the first request after sleep is slow. Keep the JVM small (the Dockerfile sets `MaxRAMPercentage=70` and the serial GC). Before demonstrating, open the health URL once to wake it. Optionally use an external pinger.
8. Neon also pauses idle databases and resumes on connection; keep the pool small.
9. Record the live URL in the README and the Postman collection.

Verify Render and Neon limits again at deployment time; free tiers change.

## 16. Final delivery checklist

- [x] Repo public, `main` green in CI
- [ ] README complete and accurate (status table updated, no false claims)
- [ ] ZIP of the final repository (without `target/` or `.env`)
- [ ] Live URL works: health, Swagger UI, register, login, a full split
- [x] OpenAPI JSON saved to `docs/openapi.json` from `/v3/api-docs`
- [ ] Postman collection tested against the live URL, or curl examples tested
- [ ] Demo written (`docs/demo-script.md`) and, if required, recorded (3 to 5 minutes): register, login, create destinations, submit 600,000, show allocations and spendable, show payments settle, show an over-allocation being blocked and fixed, show a failed payment handled, show the ledger balancing, show a duplicate submission doing nothing
- [x] Tool-choice write-up finalised, including that Claude was used as an AI assistant
- [x] Production limitations and regulatory assumptions documented

## 17. Demo story to rehearse

1. Register and log in. 2. Create four destinations (percentage and cash). 3. Submit a 600,000 salary through the sandbox.
4. Show the execution: 410,000 allocated, 190,000 spendable. 5. Watch payments settle. 6. Show a failure and an
unknown outcome being handled. 7. Show the balanced ledger and audit trail. 8. Resubmit the same salary: nothing changes.
9. Submit a salary too small for the rules: blocked, then adjust destinations and allocate.

## 17b. Open questions for the owner

- [ ] Assignment due date and any marking guide?
- [ ] Do you want the optional pay-cycle scheduler (Phase 8)?
- [ ] Is Spring Boot 4.1 acceptable to your assessor? (If not, fall back to 3.5.x and note it in the tool-choices write-up.)

## 18. Background notes for whoever continues

Owner: a Java developer experienced with Spring Boot, MySQL, REST, JPA/Hibernate, Postman and deployment, who is
strengthening backend and fintech knowledge. Explain concepts when you introduce them, and prefer one step at a
time. This is an internship assignment: correctness, security, tests and clear documentation matter more than extra features.
