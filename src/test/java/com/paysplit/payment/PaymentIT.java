package com.paysplit.payment;

import static org.assertj.core.api.Assertions.assertThat;

import com.paysplit.payment.webhook.WebhookSigner;
import com.paysplit.support.IntegrationTest;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

class PaymentIT extends IntegrationTest {

    /** One external destination with the given simulator account; returns the payment id after the salary. */
    private String[] paymentTo(String account) throws Exception {
        TestUser u = registerUser(true);
        externalDestination(u, "Dest", "FIXED", "1000", account);
        String exec = read(submitIncome(u, "5000", newRef(), 202), "$.incomeEvent.executionId");
        String paymentId = read(getJson("/api/v1/executions/" + exec + "/allocations", u.token(), 200), "$[0].paymentId");
        return new String[] {paymentId, u.token(), exec, u.id().toString()};
    }

    private String payment(String[] p) throws Exception {
        return getJson("/api/v1/payments/" + p[0], p[1], 200);
    }

    private String balancesOf(String[] p) throws Exception {
        return getJson("/api/v1/balances", p[1], 200);
    }

    private int settlementJournals(String paymentId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM ledger_transactions WHERE source_key = ?", Integer.class,
                "PAYMENT_SETTLED:" + paymentId);
    }

    private void runDue() {
        worker.runUntilIdle();
    }

    @Test
    void success() throws Exception {
        String[] p = paymentTo("0000000001");
        assertThat(settlementJournals(p[0])).isZero(); // no settlement before confirmation
        runDue();
        assertThat(payment(p)).contains("\"status\":\"SUCCESSFUL\"");
        assertThat(settlementJournals(p[0])).isEqualTo(1);
        assertThat(balancesOf(p)).contains("\"reserved\":\"0.00\"").contains("\"paidOut\":\"1000.00\"");
        assertThat(getJson("/api/v1/executions/" + p[2], p[1], 200)).contains("\"status\":\"COMPLETED\"");
    }

    @Test
    void permanentFailureReleasesFundsAndCanBeRetried() throws Exception {
        String[] p = paymentTo("0000000002");
        runDue();
        assertThat(payment(p)).contains("\"status\":\"FAILED\"").contains("ACCOUNT_CLOSED");
        assertThat(settlementJournals(p[0])).isZero();
        assertThat(balancesOf(p)).contains("\"totalSpendable\":\"5000.00\"").contains("\"reserved\":\"0.00\"");
        assertThat(getJson("/api/v1/executions/" + p[2], p[1], 200)).contains("\"status\":\"FAILED\"");

        String retried = postJson("/api/v1/payments/" + p[0] + "/retry", p[1], null, 200);
        assertThat(retried).contains("\"generation\":2").contains("-2\"");
        assertThat(balancesOf(p)).contains("\"reserved\":\"1000.00\"");
        postJson("/api/v1/payments/" + p[0] + "/retry", p[1], null, 409);
    }

    @Test
    void temporaryFailureRetriesWithTheSameReference() throws Exception {
        String[] p = paymentTo("0000000003");
        runDue();
        String first = payment(p);
        assertThat(first).contains("\"status\":\"CREATED\"");
        clock.advance(Duration.ofSeconds(31));
        runDue();
        String after = payment(p);
        assertThat(after).contains("\"status\":\"SUCCESSFUL\"");
        String attempts = getJson("/api/v1/payments/" + p[0] + "/attempts", p[1], 200);
        assertThat((String) read(attempts, "$[0].idempotencyKey")).isEqualTo(read(attempts, "$[1].idempotencyKey"));
        assertThat(simulator.moneyMovements(read(after, "$.idempotencyKey"))).isEqualTo(1);
    }

    @Test
    void pendingIsReconciled() throws Exception {
        String[] p = paymentTo("0000000004");
        runDue();
        assertThat(payment(p)).contains("\"status\":\"PENDING\"");
        assertThat(balancesOf(p)).contains("\"reserved\":\"1000.00\"");
        clock.advance(Duration.ofSeconds(31));
        runDue();
        assertThat(payment(p)).contains("\"status\":\"SUCCESSFUL\"");
    }

    @Test
    void timeoutBecomesUnknownAndIsResolvedByQueryingNeverByResending() throws Exception {
        String[] ok = paymentTo("0000000005");
        String[] bad = paymentTo("0000000006");
        runDue();
        assertThat(payment(ok)).contains("\"status\":\"UNKNOWN\"");
        assertThat(payment(bad)).contains("\"status\":\"UNKNOWN\"");
        assertThat(balancesOf(ok)).contains("\"reserved\":\"1000.00\""); // funds stay reserved while unknown
        clock.advance(Duration.ofSeconds(31));
        runDue();
        assertThat(payment(ok)).contains("\"status\":\"SUCCESSFUL\"");
        assertThat(payment(bad)).contains("\"status\":\"FAILED\"");
        String attempts = getJson("/api/v1/payments/" + ok[0] + "/attempts", ok[1], 200);
        assertThat((java.util.List<?>) read(attempts, "$[?(@.kind == 'INITIATE')]")).hasSize(1);
        assertThat(simulator.moneyMovements(read(payment(ok), "$.idempotencyKey"))).isEqualTo(1);
        assertThat(balancesOf(bad)).contains("\"totalSpendable\":\"5000.00\"");
    }

    @Test
    void reconciliationSweepFindsOverduePayments() throws Exception {
        String[] p = paymentTo("0000000004");
        runDue();
        jdbc.update("UPDATE scheduled_jobs SET status = 'COMPLETED' WHERE aggregate_id = ?::uuid AND status = 'READY'", p[0]);
        clock.advance(Duration.ofMinutes(5));
        assertThat(postJson("/api/v1/admin/reconciliation/run", adminToken(), null, 200)).contains("\"statusChecksEnqueued\":");
        runDue();
        assertThat(payment(p)).contains("\"status\":\"SUCCESSFUL\"");
    }

    @Test
    void crashDuringProviderCallIsTreatedAsUnknown() throws Exception {
        String[] p = paymentTo("0000000001");
        // simulate: step 1 committed (PROCESSING + open attempt), then the process died before step 3
        jdbc.update("UPDATE payments SET status = 'PROCESSING', attempt_count = 1 WHERE id = ?::uuid", p[0]);
        jdbc.update("INSERT INTO payment_attempts (id, payment_id, attempt_no, kind, idempotency_key, started_at) "
                + "SELECT gen_random_uuid(), id, 1, 'INITIATE', idempotency_key, now() FROM payments WHERE id = ?::uuid", p[0]);
        runDue();
        assertThat(payment(p)).contains("\"status\":\"UNKNOWN\"");
        clock.advance(Duration.ofSeconds(31));
        runDue();
        // provider never saw it -> NOT_FOUND -> re-sent with the same reference -> success, exactly one transfer
        String done = payment(p);
        assertThat(done).contains("\"status\":\"SUCCESSFUL\"").contains("\"generation\":1");
        assertThat(simulator.moneyMovements(read(done, "$.idempotencyKey"))).isEqualTo(1);
    }

    @Test
    void deactivatedDestinationSkipsUnsentPayment() throws Exception {
        TestUser u = registerUser(true);
        String d = externalDestination(u, "Dest", "FIXED", "1000", "0123490001");
        String exec = read(submitIncome(u, "5000", newRef(), 202), "$.incomeEvent.executionId");
        postJson("/api/v1/destinations/" + d + "/deactivate", u.token(), null, 200);
        runDue();
        String allocs = getJson("/api/v1/executions/" + exec + "/allocations", u.token(), 200);
        assertThat(allocs).contains("\"status\":\"SKIPPED\"");
        assertThat(balances(u)).contains("\"totalSpendable\":\"5000.00\"").contains("\"reserved\":\"0.00\"");
    }

    @Test
    void webhookSignatureTimestampAndReplayAreEnforced() throws Exception {
        String[] p = paymentTo("0000000004");
        runDue(); // PENDING
        String ref = read(payment(p), "$.idempotencyKey");
        String body = "{\"eventId\":\"evt-" + UUID.randomUUID() + "\",\"type\":\"PAYMENT_SUCCEEDED\",\"reference\":\"" + ref + "\"}";
        long now = clock.instant().getEpochSecond();

        sendWebhook(body, now, "sha256=deadbeef", 401);
        sendWebhook(body, now - 600, WebhookSigner.sign("test-webhook-secret", now - 600, body), 401);
        sendWebhook(body, now, WebhookSigner.sign("wrong-secret", now, body), 401);
        String ack = sendWebhook(body, now, WebhookSigner.sign("test-webhook-secret", now, body), 202);
        assertThat(ack).contains("\"duplicate\":false");
        String replay = sendWebhook(body, now, WebhookSigner.sign("test-webhook-secret", now, body), 202);
        assertThat(replay).contains("\"duplicate\":true");
        runDue();
        assertThat(payment(p)).contains("\"status\":\"SUCCESSFUL\"");
        assertThat(settlementJournals(p[0])).isEqualTo(1);

        // out of order: a late FAILED event after success is ignored
        String late = "{\"eventId\":\"evt-" + UUID.randomUUID() + "\",\"type\":\"PAYMENT_FAILED\",\"reference\":\"" + ref + "\"}";
        sendWebhook(late, now, WebhookSigner.sign("test-webhook-secret", now, late), 202);
        runDue();
        assertThat(payment(p)).contains("\"status\":\"SUCCESSFUL\"");
    }

    @Test
    void duplicateCallbackAndLaterReversal() throws Exception {
        String[] p = paymentTo("0000000008");
        runDue();
        String admin = adminToken();
        String acks = postJson("/api/v1/sandbox/provider/payments/" + p[0] + "/webhook?type=PAYMENT_SUCCEEDED&times=2", admin, null, 200);
        assertThat(acks).contains("\"duplicate\":true");
        runDue();
        postJson("/api/v1/sandbox/provider/payments/" + p[0] + "/reverse", admin, null, 200);
        runDue();
        assertThat(payment(p)).contains("\"status\":\"REVERSED\"");
        assertThat(balancesOf(p)).contains("\"totalSpendable\":\"5000.00\"").contains("\"paidOut\":\"0.00\"");
        assertThat(getJson("/api/v1/executions/" + p[2], p[1], 200)).contains("\"status\":\"FAILED\"");
        assertThat(getJson("/api/v1/transactions", p[1], 200)).contains("PAYMENT_REVERSED");
        assertThat(getJson("/api/v1/admin/ledger/trial-balance", admin, 200)).contains("\"balanced\":true");
    }

    @Test
    void usersOnlySeeTheirOwnPayments() throws Exception {
        String[] p = paymentTo("0000000001");
        TestUser other = registerUser(false);
        getJson("/api/v1/payments/" + p[0], other.token(), 404);
        getJson("/api/v1/payments/" + p[0] + "/attempts", other.token(), 404);
        postJson("/api/v1/payments/" + p[0] + "/retry", other.token(), null, 404);
    }

    private String sendWebhook(String body, long ts, String sig, int status) throws Exception {
        return call(MockMvcRequestBuilders.post("/api/v1/webhooks/provider")
                .header("X-PaySplit-Timestamp", String.valueOf(ts)).header("X-PaySplit-Signature", sig), null, body, status)
                .getResponse().getContentAsString();
    }
}
