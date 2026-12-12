package com.paysplit.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.jayway.jsonpath.JsonPath;
import com.paysplit.auth.service.RateLimiter;
import com.paysplit.payment.provider.SimulatedPaymentProvider;
import com.paysplit.scheduler.service.JobWorker;
import java.time.Clock;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Boots the whole application against a real PostgreSQL in Docker (never H2: constraints, triggers,
 * ON CONFLICT and SKIP LOCKED are PostgreSQL behaviour). One container is shared by all test classes.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(IntegrationTest.TestClock.class)
public abstract class IntegrationTest {

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    @TestConfiguration
    static class TestClock {
        @Bean
        @Primary
        MutableClock mutableClock() {
            return new MutableClock();
        }
    }

    @Autowired protected MockMvc mvc;
    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected MutableClock clock;
    @Autowired protected JobWorker worker;
    @Autowired protected SimulatedPaymentProvider simulator;
    @Autowired protected RateLimiter rateLimiter;
    @Autowired protected Clock injectedClock;

    protected static final String ADMIN_EMAIL = "admin@paysplit.test";
    protected static final String ADMIN_PASSWORD = "Admin-Password-123";

    public record TestUser(UUID id, String email, String token, String refreshToken, String virtualAccount) {}

    @BeforeEach
    void resetClock() {
        clock.reset();
        rateLimiter.reset();
    }

    // ---------- HTTP helpers ----------

    protected MvcResult call(MockHttpServletRequestBuilder req, String token, String body, int expectedStatus) throws Exception {
        if (token != null) req.header("Authorization", "Bearer " + token);
        if (body != null) req.contentType(MediaType.APPLICATION_JSON).content(body);
        MvcResult r = mvc.perform(req).andReturn();
        int status = r.getResponse().getStatus();
        if (expectedStatus > 0 && status != expectedStatus) {
            throw new AssertionError("Expected HTTP " + expectedStatus + " but got " + status + " for "
                    + r.getRequest().getMethod() + " " + r.getRequest().getRequestURI() + ": "
                    + r.getResponse().getContentAsString());
        }
        return r;
    }

    protected String getJson(String url, String token, int status) throws Exception {
        return call(get(url), token, null, status).getResponse().getContentAsString();
    }

    protected String postJson(String url, String token, String body, int status) throws Exception {
        return call(post(url), token, body, status).getResponse().getContentAsString();
    }

    protected String patchJson(String url, String token, String body, int status) throws Exception {
        return call(patch(url), token, body, status).getResponse().getContentAsString();
    }

    protected static <T> T read(String json, String path) {
        return JsonPath.read(json, path);
    }

    // ---------- domain helpers ----------

    protected String adminToken() throws Exception {
        return login(ADMIN_EMAIL, ADMIN_PASSWORD).token();
    }

    protected TestUser login(String email, String password) throws Exception {
        String body = postJson("/api/v1/auth/login", null,
                "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}", 200);
        return new TestUser(null, email, read(body, "$.accessToken"), read(body, "$.refreshToken"), null);
    }

    protected TestUser registerUser(boolean verified) throws Exception {
        String email = "user-" + UUID.randomUUID() + "@example.com";
        String reg = postJson("/api/v1/auth/register", null, "{\"firstName\":\"Ada\",\"lastName\":\"Obi\",\"email\":\""
                + email + "\",\"password\":\"Password123\"}", 201);
        UUID id = UUID.fromString(read(reg, "$.id"));
        if (verified) {
            patchJson("/api/v1/admin/users/" + id + "/verification", adminToken(), "{\"status\":\"VERIFIED\"}", 200);
        }
        TestUser t = login(email, "Password123");
        return new TestUser(id, email, t.token(), t.refreshToken(), read(reg, "$.virtualAccountNumber"));
    }

    protected String createPortfolio(TestUser u, String name) throws Exception {
        return read(postJson("/api/v1/portfolios", u.token(), "{\"name\":\"" + name + "\"}", 201), "$.id");
    }

    protected String externalDestination(TestUser u, String label, String valueType, String value, String account) throws Exception {
        return read(postJson("/api/v1/destinations", u.token(), "{\"type\":\"" + label + "\",\"valueType\":\"" + valueType
                + "\",\"value\":\"" + value + "\",\"target\":{\"kind\":\"EXTERNAL_ACCOUNT\",\"institutionCode\":\"058\","
                + "\"accountNumber\":\"" + account + "\",\"accountName\":\"" + label + "\"}}", 201), "$.id");
    }

    protected String portfolioDestination(TestUser u, String label, String valueType, String value, String portfolioId) throws Exception {
        return read(postJson("/api/v1/destinations", u.token(), "{\"type\":\"" + label + "\",\"valueType\":\"" + valueType
                + "\",\"value\":\"" + value + "\",\"target\":{\"kind\":\"PAYSPLIT_PORTFOLIO\",\"portfolioId\":\""
                + portfolioId + "\"}}", 201), "$.id");
    }

    protected String submitIncome(TestUser u, String amount, String reference, int expectedStatus) throws Exception {
        return postJson("/api/v1/sandbox/income-events", adminToken(), "{\"virtualAccountNumber\":\"" + u.virtualAccount()
                + "\",\"amount\":\"" + amount + "\",\"currency\":\"NGN\",\"source\":\"SIMULATED_EMPLOYER\","
                + "\"externalReference\":\"" + reference + "\"}", expectedStatus);
    }

    protected String balances(TestUser u) throws Exception {
        return getJson("/api/v1/balances", u.token(), 200);
    }

    protected String newRef() {
        return "REF-" + UUID.randomUUID();
    }
}
