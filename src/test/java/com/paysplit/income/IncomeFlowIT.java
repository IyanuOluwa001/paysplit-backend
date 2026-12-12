package com.paysplit.income;

import static org.assertj.core.api.Assertions.assertThat;

import com.paysplit.support.IntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

class IncomeFlowIT extends IntegrationTest {

    /** fromHere.md section 9: the critical end-to-end acceptance test. */
    @Test
    void workedExample600kEndToEnd() throws Exception {
        TestUser u = registerUser(true);
        String pot = createPortfolio(u, "Savings pot");
        portfolioDestination(u, "Savings", "FIXED", "200000", pot);
        externalDestination(u, "Mother", "FIXED", "100000", "0123450001");
        externalDestination(u, "Brother", "FIXED", "50000", "0123450002");
        externalDestination(u, "Investments", "PERCENTAGE", "10", "0123450003");
        String ref = newRef();

        String r = submitIncome(u, "600000", ref, 202);
        assertThat(r).contains("\"duplicate\":false").contains("\"status\":\"ALLOCATED\"");
        String executionId = read(r, "$.incomeEvent.executionId");
        String exec = getJson("/api/v1/executions/" + executionId, u.token(), 200);
        assertThat(exec).contains("\"totalAllocated\":\"410000.00\"").contains("\"unallocated\":\"190000.00\"")
                .contains("\"status\":\"PROCESSING\"");
        assertThat((List<?>) read(exec, "$.allocations")).hasSize(4);
        assertThat(balances(u)).contains("\"totalAllocated\":\"410000.00\"").contains("\"totalSpendable\":\"190000.00\"")
                .contains("\"reserved\":\"210000.00\"").contains("\"inPortfolios\":\"200000.00\"");

        worker.runUntilIdle();

        exec = getJson("/api/v1/executions/" + executionId, u.token(), 200);
        assertThat(exec).contains("\"status\":\"COMPLETED\"");
        assertThat(balances(u)).contains("\"totalSpendable\":\"190000.00\"").contains("\"reserved\":\"0.00\"")
                .contains("\"paidOut\":\"210000.00\"");
        // every payment has a unique idempotency key, at most one payment per allocation, one balanced settlement each
        assertThat(jdbc.queryForObject("SELECT COUNT(DISTINCT idempotency_key) FROM payments WHERE execution_id = ?::uuid",
                Integer.class, executionId)).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM (SELECT allocation_id FROM payments WHERE execution_id = ?::uuid "
                + "GROUP BY allocation_id HAVING COUNT(*) > 1) x", Integer.class, executionId)).isZero();
        List<String> keys = jdbc.queryForList("SELECT idempotency_key FROM payments WHERE execution_id = ?::uuid", String.class, executionId);
        keys.forEach(k -> assertThat(simulator.moneyMovements(k)).isEqualTo(1));
        assertThat(getJson("/api/v1/admin/ledger/trial-balance", adminToken(), 200)).contains("\"balanced\":true");

        // resubmitting the same income reference creates nothing new
        String again = submitIncome(u, "600000", ref, 200);
        assertThat(again).contains("\"duplicate\":true");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM split_executions WHERE user_id = ?", Integer.class, u.id())).isEqualTo(1);
        assertThat(balances(u)).contains("\"totalIncome\":\"600000.00\"");

        // reprocessing payments creates no second transfer
        jdbc.queryForList("SELECT id FROM payments WHERE execution_id = ?::uuid", java.util.UUID.class, executionId)
                .forEach(id -> jdbc.update("INSERT INTO scheduled_jobs (id, type, aggregate_id, dedup_key, status, max_attempts, "
                        + "next_attempt_at, created_at, updated_at) VALUES (gen_random_uuid(), 'PAYMENT_SUBMIT', ?, ?, 'READY', 3, now(), now(), now())",
                        id, "TEST-REPLAY:" + id));
        worker.runUntilIdle();
        keys.forEach(k -> assertThat(simulator.moneyMovements(k)).isEqualTo(1));
    }

    @Test
    void overAllocationIsBlockedThenRetriedAfterAdjusting() throws Exception {
        TestUser u = registerUser(true);
        String big = externalDestination(u, "Rent", "FIXED", "500000", "0123460001");
        String r = submitIncome(u, "300000", newRef(), 202);
        assertThat(r).contains("ALLOCATION_BLOCKED");
        String incomeId = read(r, "$.incomeEvent.id");
        assertThat(balances(u)).contains("\"totalSpendable\":\"300000.00\"").contains("\"totalAllocated\":\"0.00\"");
        postJson("/api/v1/income-events/" + incomeId + "/allocate", u.token(), null, 200); // still blocked
        assertThat(getJson("/api/v1/income-events/" + incomeId, u.token(), 200)).contains("ALLOCATION_BLOCKED");

        patchJson("/api/v1/destinations/" + big, u.token(), "{\"valueType\":\"FIXED\",\"value\":\"100000\"}", 200);
        String after = postJson("/api/v1/income-events/" + incomeId + "/allocate", u.token(), null, 200);
        assertThat(after).contains("\"status\":\"ALLOCATED\"");
        postJson("/api/v1/income-events/" + incomeId + "/allocate", u.token(), null, 409);
        assertThat(balances(u)).contains("\"totalAllocated\":\"100000.00\"").contains("\"totalSpendable\":\"200000.00\"");
    }

    @Test
    void noActiveDestinationsKeepsEverythingSpendable() throws Exception {
        TestUser u = registerUser(true);
        String d = externalDestination(u, "X", "FIXED", "100", "0123470001");
        postJson("/api/v1/destinations/" + d + "/deactivate", u.token(), null, 200);
        assertThat(submitIncome(u, "5000", newRef(), 202)).contains("NO_DESTINATIONS");
        assertThat(balances(u)).contains("\"totalSpendable\":\"5000.00\"");
    }

    @Test
    void snapshotIsUnchangedAfterEditingDestinations() throws Exception {
        TestUser u = registerUser(true);
        String pot = createPortfolio(u, "Pot");
        String d = portfolioDestination(u, "Pot", "PERCENTAGE", "25", pot);
        String r = submitIncome(u, "1000", newRef(), 202);
        String execId = read(r, "$.incomeEvent.executionId");
        patchJson("/api/v1/destinations/" + d, u.token(), "{\"type\":\"Renamed\",\"valueType\":\"PERCENTAGE\",\"value\":\"50\"}", 200);
        String exec = getJson("/api/v1/executions/" + execId, u.token(), 200);
        assertThat(exec).contains("\"type\":\"Pot\"").contains("\"percentage\":\"25.0000\"").contains("\"computedAmount\":\"250.00\"")
                .doesNotContain("Renamed");
    }

    @Test
    void inactiveAndZeroValueDestinationsAreRecordedNotPaid() throws Exception {
        TestUser u = registerUser(true);
        String pot = createPortfolio(u, "Pot");
        portfolioDestination(u, "Tiny", "PERCENTAGE", "0.0001", pot);
        String off = externalDestination(u, "Off", "FIXED", "10", "0123480001");
        postJson("/api/v1/destinations/" + off + "/deactivate", u.token(), null, 200);
        externalDestination(u, "Paid", "FIXED", "1.00", "0123480002");
        String execId = read(submitIncome(u, "5.00", newRef(), 202), "$.incomeEvent.executionId");
        String exec = getJson("/api/v1/executions/" + execId, u.token(), 200);
        assertThat((List<?>) read(exec, "$.ruleSnapshots")).hasSize(3);
        assertThat(exec).contains("\"exclusionReason\":\"INACTIVE\"").contains("\"exclusionReason\":\"ZERO_AMOUNT\"");
        assertThat((List<?>) read(exec, "$.allocations[?(@.status == 'SKIPPED')]")).hasSize(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM payments WHERE execution_id = ?::uuid", Integer.class, execId)).isEqualTo(1);
    }

    @Test
    void concurrentDuplicateSubmissionsCreateOneIncomeAndOneExecution() throws Exception {
        TestUser u = registerUser(true);
        String pot = createPortfolio(u, "Pot");
        portfolioDestination(u, "Pot", "FIXED", "100", pot);
        String ref = newRef();
        String admin = adminToken();
        String body = "{\"virtualAccountNumber\":\"" + u.virtualAccount() + "\",\"amount\":\"1000\",\"currency\":\"NGN\","
                + "\"source\":\"SIMULATED_EMPLOYER\",\"externalReference\":\"" + ref + "\"}";
        ExecutorService pool = Executors.newFixedThreadPool(6);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            Callable<Integer> c = () -> call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                    .post("/api/v1/sandbox/income-events"), admin, body, 0).getResponse().getStatus();
            results.add(pool.submit(c));
        }
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> f : results) statuses.add(f.get());
        pool.shutdown();
        assertThat(statuses).containsOnly(200, 202);
        assertThat(statuses.stream().filter(s -> s == 202).count()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM income_events WHERE external_reference = ?", Integer.class, ref)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM split_executions WHERE user_id = ?", Integer.class, u.id())).isEqualTo(1);
        assertThat(balances(u)).contains("\"totalIncome\":\"1000.00\"");
    }

    @Test
    void incomeRulesAreEnforced() throws Exception {
        TestUser unverified = registerUser(false);
        assertThat(submitIncome(unverified, "1000", newRef(), 422)).contains("USER_NOT_VERIFIED");
        TestUser u = registerUser(true);
        submitIncome(u, "0", newRef(), 400);
        submitIncome(u, "-5", newRef(), 400);
        submitIncome(u, "10.001", newRef(), 400);
        String ref = newRef();
        submitIncome(u, "100", ref, 202);
        assertThat(submitIncome(u, "200", ref, 409)).contains("REFERENCE_REUSED");
        postJson("/api/v1/sandbox/income-events", adminToken(), "{\"virtualAccountNumber\":\"9999999999\",\"amount\":\"1\","
                + "\"currency\":\"NGN\",\"source\":\"S\",\"externalReference\":\"" + newRef() + "\"}", 422);
        // a user cannot see another user's income
        TestUser other = registerUser(true);
        String id = read(submitIncome(u, "100", newRef(), 202), "$.incomeEvent.id");
        getJson("/api/v1/income-events/" + id, other.token(), 404);
    }
}
