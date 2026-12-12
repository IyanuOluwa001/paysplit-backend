# Security

Reviewed against the OWASP API Security Top 10 (2023).

| Risk | What PaySplit does |
| --- | --- |
| API1 Broken object-level authorization | Every repository query for user data includes the authenticated user id taken from the token. Another user's resource returns **404**, so ids cannot be probed. Covered by two-user tests for destinations, portfolios, income, executions and payments. |
| API2 Broken authentication | BCrypt (cost 12) password hashes. 15-minute HS256 access tokens validated by Spring Security's resource server. Opaque 256-bit refresh tokens stored only as SHA-256 hashes, rotated on every use; reusing an old token revokes the whole family. The same generic error is returned for a wrong password and an unknown email, with equal timing. |
| API3 Broken object property level authorization | Separate request DTOs: users cannot set role, email, verification or ids. Responses are DTOs without password hashes or full account numbers. |
| API4 Unrestricted resource consumption | Auth endpoints are rate limited (per IP, in memory). Request bodies are capped at 64 KB. Page size is capped at 100. |
| API5 Broken function level authorization | Roles `USER`, `ADMIN`, `SYSTEM`. `/admin/**` needs ADMIN; `/sandbox/**` needs ADMIN or SYSTEM and is switched off unless `SANDBOX_ENABLED=true`. Users can never verify themselves. |
| API6 Sensitive business flows | Income is accepted only for verified users, only from trusted actors, idempotently. Payments are idempotent at every layer. |
| API7 SSRF | The application makes no outbound calls to user-supplied URLs. |
| API8 Security misconfiguration | Deny by default; CSRF is off because there are no cookies; stateless sessions; strict CORS allow-list; actuator exposes only `health` and `info`; no stack traces in errors; non-root Docker user. |
| API9 Improper inventory | One versioned API (`/api/v1`), documented by OpenAPI. |
| API10 Unsafe consumption of APIs | Provider webhooks need an HMAC-SHA256 signature over timestamp and body, a 5-minute window, and are accepted once per event id. Provider responses never move money without a confirmed outcome. |

## Data protection

- Bank account numbers: AES-256-GCM with a random IV per value, so ciphertexts are tamper-evident. A
  keyed HMAC blind index detects duplicates. Only masked values (`******1234`) leave the API. Keys come
  from `ACCOUNT_ENCRYPTION_KEY`.
- Secrets (`JWT_SECRET`, `ACCOUNT_ENCRYPTION_KEY`, `WEBHOOK_SECRET`, database password, admin password)
  come from environment variables only. `.env` is git-ignored. The application refuses to start
  without a strong JWT secret and a valid encryption key.
- Logs never contain passwords, tokens, keys or full account numbers. Request DTOs mask these in
  `toString()`.
- The audit log is append-only (database trigger) and records registration, logins (success and
  failure), logout, token reuse, verification changes, destination changes, income, executions,
  payment outcomes, dead jobs and ledger checks.

## Deployment

HTTPS is provided by Render. Neon connections use `sslmode=require`.

## Production gaps (sandbox only)

Keys should live in a KMS with rotation; rate limiting needs a shared store across instances; real KYC/AML
and NDPA 2023 compliance are required; and an external penetration test should be done.
