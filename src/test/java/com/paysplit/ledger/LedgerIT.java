package com.paysplit.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paysplit.ledger.entity.LedgerAccount;
import com.paysplit.ledger.service.Leg;
import com.paysplit.ledger.service.LedgerService;
import com.paysplit.support.IntegrationTest;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

class LedgerIT extends IntegrationTest {
    @Autowired LedgerService ledger;
    @Autowired TransactionTemplate tx;

    private static BigDecimal m(String s) { return new BigDecimal(s); }

    @Test
    void duplicateSourceKeyPostsNothing() throws Exception {
        TestUser u = registerUser(false);
        UUID income = UUID.randomUUID();
        java.util.Optional<UUID> first = tx.execute(s -> ledger.recordIncome(u.id(), income, m("100.00")));
        java.util.Optional<UUID> second = tx.execute(s -> ledger.recordIncome(u.id(), income, m("100.00")));
        assertThat(first).isPresent();
        assertThat(second).isEmpty();
        assertThat(balances(u)).contains("\"totalSpendable\":\"100.00\"");
    }

    @Test
    void postedJournalsAreImmutable() throws Exception {
        TestUser u = registerUser(false);
        tx.execute(s -> ledger.recordIncome(u.id(), UUID.randomUUID(), m("50.00")));
        assertThatThrownBy(() -> jdbc.update("UPDATE ledger_entries SET amount = 1 WHERE amount = 50.00"))
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM ledger_transactions WHERE user_id = ?", u.id()))
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM audit_logs")).hasMessageContaining("append-only");
    }

    @Test
    void unbalancedJournalIsRejectedByTheDatabase() throws Exception {
        TestUser u = registerUser(false);
        UUID spendable = ledger.spendable(u.id());
        // bypass the service's own check to prove the deferred trigger catches it at commit
        assertThatThrownBy(() -> tx.executeWithoutResult(s -> {
            UUID t = UUID.randomUUID();
            jdbc.update("INSERT INTO ledger_transactions (id, source_key, type, posted_at) VALUES (?, ?, 'INCOME_RECEIVED', now())",
                    t, "TEST:" + t);
            jdbc.update("INSERT INTO ledger_entries (id, transaction_id, account_id, direction, amount, currency, created_at) "
                    + "VALUES (?, ?, ?, 'CREDIT', 10, 'NGN', now())", UUID.randomUUID(), t, spendable);
        })).hasMessageContaining("unbalanced");
        assertThatThrownBy(() -> tx.execute(s -> ledger.post("X:" + UUID.randomUUID(),
                com.paysplit.ledger.entity.JournalType.INCOME_RECEIVED, u.id(), null, null,
                List.of(Leg.debit(LedgerAccount.INCOME_CLEARING_ID, m("10")), Leg.credit(spendable, m("9"))))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void spendableNeverGoesNegativeEvenUnderConcurrency() throws Exception {
        TestUser u = registerUser(false);
        tx.execute(s -> ledger.recordIncome(u.id(), UUID.randomUUID(), m("100.00")));
        ExecutorService pool = Executors.newFixedThreadPool(8);
        AtomicInteger ok = new AtomicInteger();
        List<Future<?>> fs = new java.util.ArrayList<>();
        for (int i = 0; i < 20; i++) {
            fs.add(pool.submit(() -> {
                try {
                    tx.execute(s -> ledger.reserveForPayment(u.id(), UUID.randomUUID(), 1, m("10.00")));
                    ok.incrementAndGet();
                } catch (RuntimeException expected) { /* insufficient funds */ }
            }));
        }
        for (Future<?> f : fs) f.get();
        pool.shutdown();
        assertThat(ok.get()).isEqualTo(10);
        String b = balances(u);
        assertThat(b).contains("\"totalSpendable\":\"0.00\"").contains("\"reserved\":\"100.00\"");
    }

    @Test
    void reversalIsANewJournalThatPointsAtTheOriginal() throws Exception {
        TestUser u = registerUser(false);
        UUID payment = UUID.randomUUID();
        tx.execute(s -> {
            ledger.recordIncome(u.id(), UUID.randomUUID(), m("30.00"));
            ledger.reserveForPayment(u.id(), payment, 1, m("30.00"));
            ledger.settlePayment(u.id(), payment, m("30.00"));
            return ledger.reversePayment(u.id(), payment, m("30.00"));
        });
        Integer linked = jdbc.queryForObject("SELECT COUNT(*) FROM ledger_transactions r JOIN ledger_transactions o "
                + "ON r.reverses_id = o.id WHERE r.source_key = ?", Integer.class, "PAYMENT_REVERSED:" + payment);
        assertThat(linked).isEqualTo(1);
        assertThat(balances(u)).contains("\"totalSpendable\":\"30.00\"").contains("\"paidOut\":\"0.00\"");
        assertThat(ledger.trialBalance().balanced()).isTrue();
    }
}
