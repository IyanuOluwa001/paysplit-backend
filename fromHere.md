Deployment (Render + Neon)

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
