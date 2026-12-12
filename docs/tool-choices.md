# Tool choices

Only tools actually used in this project are listed.

| Tool | Used for | Why |
| --- | --- | --- |
| **Java 21** | Language | Long-term support release; records, pattern matching and text blocks keep the code short. |
| **Spring Boot 4.1.3** | Application framework | Owner's existing expertise. Version 4.x because 3.5 lost free security support on 30 June 2026. |
| **Spring Web MVC** | REST API | Mature, synchronous model that fits a transactional money workflow. |
| **Spring Security + OAuth2 resource server (Nimbus JOSE)** | Authentication | Built-in JWT signing and validation; no third-party JWT library needed. |
| **Spring Data JPA / Hibernate 7** | Persistence | Entities, repositories, pessimistic and optimistic locking. |
| **Spring JDBC (`JdbcTemplate`)** | A few SQL statements | `INSERT ... ON CONFLICT DO NOTHING RETURNING` and `FOR UPDATE SKIP LOCKED`, which JPA cannot express. |
| **Bean Validation** | Input validation | Declarative constraints on request DTOs. |
| **Spring Boot Actuator** | Health and info endpoints | Render health checks. |
| **PostgreSQL** (16 in tests, Neon in deployment) | Database | Transactions, constraints, triggers, partial indexes, `SKIP LOCKED`; a free tier exists on Neon. |
| **Flyway** | Schema migrations | Versioned SQL migrations, applied on startup. |
| **springdoc-openapi 3.2.1** | OpenAPI and Swagger UI | Generated from the code, so it stays accurate. |
| **JUnit 5, AssertJ, JsonPath, MockMvc** | Tests | Standard Spring testing stack. |
| **Testcontainers 2** | Integration tests | Real PostgreSQL in Docker instead of H2, so constraints and locking are really tested. |
| **Maven + Maven Wrapper** | Build | Owner's existing tool; the wrapper means no local Maven install is needed. |
| **Docker / Docker Compose** | Packaging and local run | Same image locally and on Render. |
| **GitHub Actions** | CI | Runs `./mvnw verify` (unit and integration tests) on every push and pull request. |
| **Dependabot** | Dependency updates | Weekly vulnerability and version updates for Maven, Actions and Docker. |
| **Render** | App hosting (planned) | Free Docker web service with HTTPS. |
| **Neon** | Database hosting (planned) | Free PostgreSQL that does not expire (Render's free database expires after 30 days). |
| **Claude (Anthropic) via Claude Code** | AI assistant | Helped write code, tests and documentation. Every result claimed here was produced by actually running the build and tests. |

## Deliberately not used

Kafka, RabbitMQ and Redis: the PostgreSQL job table gives atomic outbox semantics without more
infrastructure. Microservices: one developer, one instance. H2: it does not behave like PostgreSQL.
Bucket4j: a 40-line in-memory token bucket is enough for one instance, with no extra dependency.
