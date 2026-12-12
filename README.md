# PaySplit Backend

Splits a **simulated** salary across user-defined destinations. No real money, bank or provider is involved.

## Status

| Part | State |
| --- | --- |
| Split engine | Done. 8 tests passed (javac 21, JUnit 5.10) |
| Foundation (Spring, security, errors, Docker, CI) | Written, **not yet compiled or run** |
| Authentication, destinations, ledger, income, jobs, payments, APIs | Not started |
| Deployment, Postman collection | Not started |

## Run

Requires JDK 21, Maven 3.9+ and Docker.

    cp .env.example .env      # set DB_PASSWORD
    docker compose up --build
    curl http://localhost:8080/actuator/health

Swagger UI: `http://localhost:8080/swagger-ui/index.html`

    mvn test      # unit tests, no Docker needed
    mvn verify    # also integration tests, needs Docker

## Approach

A modular monolith. The split engine is plain Java with no framework or database, so its money rules
can be tested in isolation. See `docs/architecture.md` and `docs/tool-choices.md`.

## Limitations

Educational sandbox. Real operation would need a licensed payment partner or regulatory authorisation,
data protection compliance, KYC/AML controls and a security assessment.
