# Tool choice and workflow

PaySplit is a simulated backend that splits a salary into destinations and records every movement in
a double-entry ledger. This file lists the tools used, the live deployment, how the work was done,
and the key flows running end to end.

## Live deployment

The API runs on Render (free Docker web service) with a Neon PostgreSQL database, in Frankfurt.

| Item | URL |
| --- | --- |
| API base | https://paysplit-backend-63v7.onrender.com/api/v1 |
| Health | https://paysplit-backend-63v7.onrender.com/actuator/health |
| Swagger UI | https://paysplit-backend-63v7.onrender.com/swagger-ui.html |
| OpenAPI JSON | https://paysplit-backend-63v7.onrender.com/v3/api-docs |

Checked on 12 December 2026: health returned `200` with `{"groups":["liveness","readiness"],"status":"UP"}`,
the OpenAPI document returned `200`, and a login with a wrong password returned a correct `401`
Problem Details response.

The free instance sleeps after 15 idle minutes. The first request after sleep can take a minute or
more. Open the health URL once before a demo to wake it.

### Screenshots (Short Demo Snapshots of Actual Live Test)

| Screenshot | What it shows |
| --- | --- |
| ![Neon dashboard](images/1.%20Neon%20Dashboard.png) | The Neon project `paysplit-backend`, branch `production`, region Frankfurt, free plan. |
| ![Render setup](images/2.%20Render%20Setup.png) | The Render "New service" screen, where the repo is connected as a web service. |
| ![Render deploy](images/3.%20Render%20Live%20Deploy.png) | A deploy that ended `Deploy succeeded` and reports the service as live. |
| ![Postman collection](images/4.%20Postman%20Test%20and%20Check.png) | The PaySplit Postman collection, with folders for auth, destinations, salary, payments, ledger, over-allocation and admin. |
| ![Live URL](images/5.%20Render%20Live%20URL.png) | The live service answering with a `401` Problem Details response and a correlation id. |
| ![Swagger UI live](images/6.%20Render%20Swagger%20Live%20URL.png) | Swagger UI on the live URL, showing the webhook, sandbox, portfolio and payment endpoints. |

## Tools and why

Only tools that the project uses are listed.

| Tool | Used for | Why |
| --- | --- | --- |
| Java 21 | Language | Long-term support release. Records and pattern matching keep the code short. |
| Spring Boot 4.1.3 | Framework | Existing knowledge of the owner. Version 4.x has free security support. |
| Spring Web MVC | REST API | Simple synchronous model that fits a transactional money flow. |
| Spring Security with OAuth2 resource server | Auth | Built-in JWT signing and validation. No extra JWT library. |
| Spring Data JPA / Hibernate 7 | Persistence | Entities, repositories and row locking. |
| Spring JDBC (`JdbcTemplate`) | A few SQL statements | `ON CONFLICT DO NOTHING` and `FOR UPDATE SKIP LOCKED`, which JPA cannot write. |
| Bean Validation | Input checks | Declarative rules on request objects. |
| Spring Boot Actuator | Health | The Render health check path. |
| PostgreSQL | Database | Transactions, constraints, triggers, partial indexes and `SKIP LOCKED`. |
| Neon | Database host | Free PostgreSQL that does not expire. Render's free database stops after 30 days. |
| Flyway | Schema changes | Versioned SQL migrations, applied at startup. |
| springdoc-openapi 3.2.1 | API docs | Swagger UI and the OpenAPI file, generated from the code. |
| JUnit 5, AssertJ, MockMvc | Tests | The standard Spring test stack. |
| Testcontainers | Integration tests | Real PostgreSQL in Docker, not H2. Constraints and locking are really tested. |
| Maven Wrapper | Build | No local Maven install needed. |
| Docker / Docker Compose | Package and local run | The same image runs locally and on Render. |
| GitHub Actions | CI | Runs unit and integration tests on each push and pull request. |
| Dependabot | Updates | Weekly version and security updates. |
| Render | App host | Free Docker service with HTTPS. |

Not used on purpose: Kafka, RabbitMQ and Redis (the PostgreSQL job table gives atomic outbox
semantics), microservices (one developer, one instance), H2 (it does not act like PostgreSQL) and
Bucket4j (a small in-memory limiter is enough for one instance).

## Workflow

1. **Decide the rules first.** Money rules came before code: percentages of gross income, round down
   to the kobo, over-allocation allocates nothing, and a posted journal never changes.
2. **Build in phases.** Auth, destinations, ledger, income, executions, payments, jobs and hardening
   were each written, tested and committed before the next one started.
3. **Run the tests in a real database.** Unit tests run with `mvn test`. Integration tests run with
   `mvn verify` and start PostgreSQL in Docker through Testcontainers.
4. **Deploy thin and early.** A Docker image went to Render with a Neon database after the first
   working phase, then again after each phase. The same image is used locally and live.
5. **Check, then claim.** No test result or endpoint was claimed without a real run. CI repeats the
   full test run on every push.

## Key flows, end to end

### 1. A user joins and an admin verifies them

A person registers and gets a virtual account number with status `PENDING`. The admin calls
`PATCH /api/v1/admin/users/{id}/verification` and the user becomes `VERIFIED`. The user logs in and
gets a 15-minute access token plus a refresh token. Income is accepted only for verified users.

### 2. Salary in, split out, ledger posted

The admin posts a salary of 600,000 to `POST /api/v1/sandbox/income-events`. In one database
transaction the app:

- stores the income event, and rejects a repeated reference;
- posts the ledger journal: income clearing debit, user spendable credit;
- locks the user row and reads the destinations;
- runs the pure split engine: 200,000 savings, 100,000 mother, 50,000 brother, 10% investments;
- writes the execution, copy of each rule used, and four allocations.

The reply is `202` with the execution id. The balances show 410,000 allocated and 190,000
spendable. The ledger has a matching journal for every movement, and debits equal credits.

### 3. Two kinds of destination, two paths

A **portfolio** target pays at once: the money moves from spendable to the portfolio account in the
ledger, with no provider call. An **external account** target reserves the money and queues a
`PAYMENT_SUBMIT` job in the same transaction. Reserved money is not spendable.

### 4. Payments settle through a simulated bank

The worker claims jobs with `FOR UPDATE SKIP LOCKED`, calls the provider outside any transaction,
and posts the result. The simulator acts as the bank:

- Mother's account succeeds.
- Brother's account `0000000002` fails for good. Its 50,000 returns to spendable, and the execution
  becomes `PARTIALLY_COMPLETED`.
- Investments' account `0000000004` stays `PENDING`, then succeeds on the next status query.

A timeout becomes `UNKNOWN`, and the app asks the provider for the result. It never sends a blind
retry, because a second send can pay twice.

### 5. Webhooks and reconciliation close the gaps

The provider sends signed webhooks (HMAC-SHA256 over timestamp and body, 5-minute window, one row
per event id). A duplicate callback is stored once and ignored. Every minute a sweep asks about
payments that stay pending or unknown for more than 2 minutes. A nightly check proves the trial
balance still balances and writes the result to the audit log.

### 6. Over-allocation blocks, it does not guess

A salary of 300,000 with the same rules cannot cover them. The app allocates nothing, marks the
income `ALLOCATION_BLOCKED` and leaves all 300,000 spendable. The user lowers a destination and calls
`POST /api/v1/income-events/{id}/allocate`. The split then runs and the income becomes `ALLOCATED`.

### 7. The same salary twice changes nothing

A repeated salary reference returns `duplicate: true` and posts no second journal. Idempotency keys,
unique source keys and unique provider references block double work at every layer.

## OpenAPI specification, and how to try the API

The app writes its own OpenAPI description from the code. The springdoc library reads the
controllers, the annotations and the request objects, and serves one JSON file that lists every
path, method, input, response and security rule. The file is always the same as the running code.
The project does not keep a hand-written spec that can fall out of date.

### The specification

| Item | Where |
| --- | --- |
| Live OpenAPI 3.1 file | https://paysplit-backend-63v7.onrender.com/v3/api-docs |
| Local file (app on port 8080) | http://localhost:8080/v3/api-docs |
| Saved copy in the repo | [docs/openapi.json](docs/openapi.json) — 44 paths, taken from a local run |
| What it describes | `/api/v1` resources, the JWT bearer rule, Problem Details errors, and the `Idempotency-Key` header where the app needs it |

The saved copy has `servers: http://localhost:18080`. If you need the live copy, download it again:

```bash
curl -s https://paysplit-backend-63v7.onrender.com/v3/api-docs -o openapi.json
```

You can load the file into any OpenAPI tool: Swagger Editor, Postman, Insomnia, or a client
generator.

### Way 1: Swagger UI (no install)

Open https://paysplit-backend-63v7.onrender.com/swagger-ui.html. This page is built from the same
specification and can send requests.

1. Call `POST /api/v1/auth/login` with the admin email and password. Copy `accessToken`.
2. Click **Authorize** and paste the token. Swagger adds `Authorization: Bearer <token>` to later calls.
3. Run the other endpoints in the order of the flows above.

On a local run the same page is at http://localhost:8080/swagger-ui.html.

### Way 2: Postman collection

1. Open Postman, choose **Import**, and select `postman/paysplit-collection.json`.
2. The collection variable `baseUrl` already points at the live service. Change it to
   `http://localhost:8080/api/v1` to use your own instance.
3. Set `adminEmail` and `adminPassword` to the values in your `ADMIN_EMAIL` and `ADMIN_PASSWORD`.
4. Run the folders in order: **1 Auth** → **2 Destinations** → **3 Salary and split** →
   **4 Payments** → **5 Ledger and audit** → **6 Over-allocation** → **7 Admin**.

The requests save what they need. Login stores `token` and `adminToken`, register stores `userId`,
and each create call stores the new id. The collections also check the reply: `201` on a create,
`410000.00` allocated on the salary run, `duplicate: true` on the repeat.

### Way 3: curl

[docs/api-examples.md](docs/api-examples.md) holds 36 curl commands with the expected replies. Start
with this block:

```bash
BASE=http://localhost:8080/api/v1   # or https://paysplit-backend-63v7.onrender.com/api/v1

curl -s -X POST $BASE/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"admin@example.com","password":"<ADMIN_PASSWORD>"}'
```

Copy `accessToken` from the reply and send it as `-H "Authorization: Bearer $TOKEN"`. Money is a
string in every request and reply. Errors come back as Problem Details with `status`, `code`,
`detail` and `correlationId`.

### What to expect

- The free instance may be asleep. Open the health URL first and wait. It can take a minute or more.
- A wrong password returns `401` with `code: INVALID_CREDENTIALS`.
- A salary reference that you already used returns `200` with `duplicate: true` and no new ledger
  journal.
