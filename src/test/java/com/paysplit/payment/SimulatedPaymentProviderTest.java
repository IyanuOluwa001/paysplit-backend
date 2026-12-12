package com.paysplit.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.paysplit.payment.provider.PaymentInstruction;
import com.paysplit.payment.provider.ProviderOutcome;
import com.paysplit.payment.provider.ProviderTimeoutException;
import com.paysplit.payment.provider.SimulatedPaymentProvider;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class SimulatedPaymentProviderTest {
    private final SimulatedPaymentProvider sim = new SimulatedPaymentProvider();

    private PaymentInstruction to(String account, String ref) {
        return new PaymentInstruction(ref, new BigDecimal("100.00"), "NGN", "058", account, "Test");
    }

    @Test
    void sameReferenceNeverMovesMoneyTwice() throws Exception {
        assertEquals(ProviderOutcome.SUCCESS, sim.initiatePayment(to("0123456789", "r1")).outcome());
        assertEquals(ProviderOutcome.SUCCESS, sim.initiatePayment(to("0123456789", "r1")).outcome());
        assertEquals(1, sim.moneyMovements("r1"));
    }

    @Test
    void scenarios() throws Exception {
        assertEquals(ProviderOutcome.FAILED_PERMANENT, sim.initiatePayment(to("0000000002", "p")).outcome());
        assertEquals(ProviderOutcome.FAILED_TEMPORARY, sim.initiatePayment(to("0000000003", "t")).outcome());
        assertEquals(ProviderOutcome.SUCCESS, sim.initiatePayment(to("0000000003", "t")).outcome());
        assertEquals(ProviderOutcome.PENDING, sim.initiatePayment(to("0000000004", "q")).outcome());
        assertEquals(ProviderOutcome.SUCCESS, sim.reconcilePayment("q").outcome());
        assertThrows(ProviderTimeoutException.class, () -> sim.initiatePayment(to("0000000005", "ts")));
        assertEquals(ProviderOutcome.SUCCESS, sim.reconcilePayment("ts").outcome());
        assertThrows(ProviderTimeoutException.class, () -> sim.initiatePayment(to("0000000006", "tf")));
        assertEquals(ProviderOutcome.FAILED_PERMANENT, sim.reconcilePayment("tf").outcome());
        assertEquals(ProviderOutcome.NOT_FOUND, sim.reconcilePayment("never-sent").outcome());
        assertEquals(1, sim.moneyMovements("ts"));
        assertEquals(0, sim.moneyMovements("tf"));
    }
}
