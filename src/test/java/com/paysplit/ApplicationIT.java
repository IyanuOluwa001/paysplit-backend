package com.paysplit;

import static org.assertj.core.api.Assertions.assertThat;

import com.paysplit.support.IntegrationTest;
import org.junit.jupiter.api.Test;

class ApplicationIT extends IntegrationTest {

    @Test
    void healthIsPublicAndUp() throws Exception {
        assertThat(getJson("/actuator/health", null, 200)).contains("\"UP\"");
    }

    @Test
    void docsArePublic() throws Exception {
        String api = getJson("/v3/api-docs", null, 200);
        assertThat(api).contains("PaySplit API").contains("/api/v1/destinations").contains("bearerAuth");
    }

    @Test
    void denyByDefault() throws Exception {
        assertThat(getJson("/api/v1/anything", null, 401)).contains("UNAUTHORIZED");
        assertThat(getJson("/api/v1/destinations", null, 401)).contains("correlationId");
        call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/actuator/env"), null, null, 401);
        call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/not-an-api"), adminToken(), null, 403);
    }

    @Test
    void ledgerStartsBalanced() {
        Integer unbalanced = jdbc.queryForObject("""
                SELECT COUNT(*) FROM (SELECT transaction_id FROM ledger_entries GROUP BY transaction_id
                HAVING SUM(CASE WHEN direction='DEBIT' THEN amount ELSE -amount END) <> 0) x""", Integer.class);
        assertThat(unbalanced).isZero();
    }
}
