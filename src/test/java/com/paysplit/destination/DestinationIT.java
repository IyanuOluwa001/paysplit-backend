package com.paysplit.destination;

import static org.assertj.core.api.Assertions.assertThat;

import com.paysplit.support.IntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DestinationIT extends IntegrationTest {

    @Test
    void accountNumbersAreEncryptedAtRestAndMaskedInResponses() throws Exception {
        TestUser u = registerUser(false);
        String id = externalDestination(u, "Mother", "FIXED", "100000", "0123456789");
        String body = getJson("/api/v1/destinations/" + id, u.token(), 200);
        assertThat(body).contains("******6789").doesNotContain("0123456789");
        String stored = jdbc.queryForObject("SELECT account_number_encrypted FROM destinations WHERE id = ?::uuid", String.class, id);
        assertThat(stored).doesNotContain("0123456789");
        assertThat(getJson("/api/v1/audit-logs", u.token(), 200)).doesNotContain("0123456789");
    }

    @Test
    void otherUsersGet404() throws Exception {
        TestUser a = registerUser(false);
        TestUser b = registerUser(false);
        String id = externalDestination(a, "Mother", "FIXED", "100", "0123456780");
        getJson("/api/v1/destinations/" + id, b.token(), 404);
        patchJson("/api/v1/destinations/" + id, b.token(), "{\"type\":\"Hacked\"}", 404);
        postJson("/api/v1/destinations/" + id + "/deactivate", b.token(), null, 404);
        assertThat(getJson("/api/v1/destinations", b.token(), 200)).contains("\"totalElements\":0");
        String portfolio = createPortfolio(a, "Mine");
        getJson("/api/v1/portfolios/" + portfolio, b.token(), 404);
        // b cannot point a destination at a's portfolio
        postJson("/api/v1/destinations", b.token(), "{\"type\":\"x\",\"valueType\":\"FIXED\",\"value\":\"1\",\"target\":"
                + "{\"kind\":\"PAYSPLIT_PORTFOLIO\",\"portfolioId\":\"" + portfolio + "\"}}", 404);
    }

    @Test
    void activePercentagesCannotExceed100() throws Exception {
        TestUser u = registerUser(false);
        externalDestination(u, "A", "PERCENTAGE", "60", "1111111111");
        String b = externalDestination(u, "B", "PERCENTAGE", "40", "2222222222");
        String r = postJson("/api/v1/destinations", u.token(), "{\"type\":\"C\",\"valueType\":\"PERCENTAGE\",\"value\":\"0.5\","
                + "\"target\":{\"kind\":\"EXTERNAL_ACCOUNT\",\"institutionCode\":\"058\",\"accountNumber\":\"3333333333\"}}", 422);
        assertThat(r).contains("PERCENTAGE_TOTAL_EXCEEDED");
        postJson("/api/v1/destinations/" + b + "/deactivate", u.token(), null, 200);
        externalDestination(u, "C", "PERCENTAGE", "40", "3333333333");
        postJson("/api/v1/destinations/" + b + "/activate", u.token(), null, 422);
    }

    @Test
    void invalidValuesAndTargetsAreRejected() throws Exception {
        TestUser u = registerUser(false);
        String base = "{\"type\":\"X\",\"valueType\":\"%s\",\"value\":\"%s\",\"target\":{\"kind\":\"EXTERNAL_ACCOUNT\","
                + "\"institutionCode\":\"058\",\"accountNumber\":\"4444444444\"}}";
        postJson("/api/v1/destinations", u.token(), base.formatted("FIXED", "10.001"), 400);
        postJson("/api/v1/destinations", u.token(), base.formatted("FIXED", "-1"), 400);
        postJson("/api/v1/destinations", u.token(), base.formatted("PERCENTAGE", "100.5"), 400);
        postJson("/api/v1/destinations", u.token(), base.formatted("PERCENTAGE", "1.00001"), 400);
        postJson("/api/v1/destinations", u.token(), "{\"type\":\"X\",\"valueType\":\"FIXED\",\"value\":\"1\",\"target\":"
                + "{\"kind\":\"EXTERNAL_ACCOUNT\",\"institutionCode\":\"058\",\"accountNumber\":\"123\"}}", 400);
        postJson("/api/v1/destinations", u.token(), "{\"type\":\"X\",\"valueType\":\"FIXED\",\"value\":\"1\",\"target\":"
                + "{\"kind\":\"PAYSPLIT_PORTFOLIO\"}}", 400);
        externalDestination(u, "X", "FIXED", "1", "4444444444");
        postJson("/api/v1/destinations", u.token(), base.formatted("FIXED", "2"), 409); // same external account
    }

    @Test
    void idempotencyKeyReturnsTheSameDestination() throws Exception {
        TestUser u = registerUser(false);
        String body = "{\"type\":\"Rent\",\"valueType\":\"FIXED\",\"value\":\"5000\",\"target\":{\"kind\":\"EXTERNAL_ACCOUNT\","
                + "\"institutionCode\":\"058\",\"accountNumber\":\"5555555555\"}}";
        String key = UUID.randomUUID().toString();
        var req1 = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/destinations").header("Idempotency-Key", key);
        var req2 = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/destinations").header("Idempotency-Key", key);
        String first = call(req1, u.token(), body, 201).getResponse().getContentAsString();
        String second = call(req2, u.token(), body, 201).getResponse().getContentAsString();
        assertThat((String) read(second, "$.id")).isEqualTo(read(first, "$.id"));
        var req3 = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/destinations").header("Idempotency-Key", key);
        call(req3, u.token(), body.replace("5000", "6000"), 409);
    }

    @Test
    void previewRunsTheEngineWithoutSideEffects() throws Exception {
        TestUser u = registerUser(false);
        String pot = createPortfolio(u, "Savings");
        portfolioDestination(u, "Savings", "FIXED", "200000", pot);
        externalDestination(u, "Mother", "FIXED", "100000", "6666666661");
        externalDestination(u, "Brother", "FIXED", "50000", "6666666662");
        externalDestination(u, "Invest", "PERCENTAGE", "10", "6666666663");
        String p = postJson("/api/v1/destinations/preview", u.token(), "{\"salary\":\"600000\"}", 200);
        assertThat(p).contains("\"totalAllocated\":\"410000.00\"").contains("\"spendable\":\"190000.00\"");
        String small = postJson("/api/v1/destinations/preview", u.token(), "{\"salary\":\"300000\"}", 200);
        assertThat(small).contains("OVER_ALLOCATED");
        assertThat(balances(u)).contains("\"totalIncome\":\"0.00\"");
    }
}
