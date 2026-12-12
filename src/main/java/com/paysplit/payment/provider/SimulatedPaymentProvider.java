package com.paysplit.payment.provider;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * In-memory fake bank. Behaviour is chosen by the destination account number:
 *
 *   0000000001  success (any other number also succeeds)
 *   0000000002  permanent failure (account closed)
 *   0000000003  temporary failure on the first call, success on the next
 *   0000000004  pending, then success when queried
 *   0000000005  timeout, but the transfer actually succeeded
 *   0000000006  timeout, and the transfer actually failed
 *   0000000007  success, and the provider sends its webhook twice (use the sandbox webhook endpoint)
 *   0000000008  success, later reversed (use the sandbox reverse endpoint)
 *
 * Idempotent by reference like a real provider: initiating the same reference again never moves money twice.
 * State is lost on restart; a status query for an unknown reference returns NOT_FOUND, which is safe to re-send.
 */
@Component
public class SimulatedPaymentProvider implements PaymentProvider {
    public static final String NAME = "SIMULATED_BANK";

    private final Map<String, Transfer> transfers = new ConcurrentHashMap<>();
    private final Map<String, Integer> temporaryFailures = new ConcurrentHashMap<>();

    enum Scenario { SUCCESS, PERMANENT_FAILURE, TEMPORARY_FAILURE, PENDING_THEN_SUCCESS, TIMEOUT_SUCCESS,
        TIMEOUT_FAILURE, DUPLICATE_CALLBACK, LATER_REVERSAL }

    static final class Transfer {
        final Scenario scenario;
        volatile ProviderOutcome outcome;
        volatile int moneyMovements;
        volatile boolean reversed;

        Transfer(Scenario scenario, ProviderOutcome outcome) {
            this.scenario = scenario;
            this.outcome = outcome;
        }
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public ProviderResponse initiatePayment(PaymentInstruction i) throws ProviderTimeoutException {
        Scenario scenario = scenarioFor(i.accountNumber());
        Transfer existing = transfers.get(i.reference());
        if (existing != null) {
            return response(existing); // duplicate request: report, never move money again
        }
        if (scenario == Scenario.TEMPORARY_FAILURE && temporaryFailures.merge(i.reference(), 1, Integer::sum) == 1) {
            return new ProviderResponse(ProviderOutcome.FAILED_TEMPORARY, "SERVICE_UNAVAILABLE", "Try again later");
        }
        Transfer t = switch (scenario) {
            case PERMANENT_FAILURE, TIMEOUT_FAILURE -> new Transfer(scenario, ProviderOutcome.FAILED_PERMANENT);
            case PENDING_THEN_SUCCESS -> new Transfer(scenario, ProviderOutcome.PENDING);
            default -> new Transfer(scenario, ProviderOutcome.SUCCESS);
        };
        if (t.outcome == ProviderOutcome.SUCCESS) {
            t.moneyMovements++;
        }
        Transfer raced = transfers.putIfAbsent(i.reference(), t);
        if (raced != null) {
            return response(raced);
        }
        if (scenario == Scenario.TIMEOUT_SUCCESS || scenario == Scenario.TIMEOUT_FAILURE) {
            throw new ProviderTimeoutException("Simulated timeout after the provider processed the request");
        }
        return response(t);
    }

    @Override
    public ProviderResponse reconcilePayment(String reference) {
        Transfer t = transfers.get(reference);
        if (t == null) {
            return new ProviderResponse(ProviderOutcome.NOT_FOUND, "NOT_FOUND", "No transfer with this reference");
        }
        if (t.outcome == ProviderOutcome.PENDING) {
            t.outcome = ProviderOutcome.SUCCESS; // pending settles by the time we ask
            t.moneyMovements++;
        }
        return response(t);
    }

    /** Sandbox: the bank reverses a successful transfer. Returns false if there is nothing to reverse. */
    public boolean reverse(String reference) {
        Transfer t = transfers.get(reference);
        if (t == null || t.outcome != ProviderOutcome.SUCCESS || t.reversed) {
            return false;
        }
        t.reversed = true;
        return true;
    }

    /** For tests: how many times money actually moved for a reference (must never exceed 1). */
    public int moneyMovements(String reference) {
        Transfer t = transfers.get(reference);
        return t == null ? 0 : t.moneyMovements;
    }

    public void reset() {
        transfers.clear();
        temporaryFailures.clear();
    }

    private static ProviderResponse response(Transfer t) {
        return switch (t.outcome) {
            case SUCCESS -> new ProviderResponse(ProviderOutcome.SUCCESS, t.reversed ? "REVERSED" : "COMPLETED", null);
            case PENDING -> new ProviderResponse(ProviderOutcome.PENDING, "PROCESSING", null);
            case FAILED_PERMANENT -> new ProviderResponse(ProviderOutcome.FAILED_PERMANENT, "ACCOUNT_CLOSED",
                    "Beneficiary account is closed");
            default -> new ProviderResponse(t.outcome, t.outcome.name(), null);
        };
    }

    static Scenario scenarioFor(String accountNumber) {
        if (accountNumber == null || !accountNumber.startsWith("00000000")) {
            return Scenario.SUCCESS;
        }
        return switch (accountNumber.substring(8)) {
            case "02" -> Scenario.PERMANENT_FAILURE;
            case "03" -> Scenario.TEMPORARY_FAILURE;
            case "04" -> Scenario.PENDING_THEN_SUCCESS;
            case "05" -> Scenario.TIMEOUT_SUCCESS;
            case "06" -> Scenario.TIMEOUT_FAILURE;
            case "07" -> Scenario.DUPLICATE_CALLBACK;
            case "08" -> Scenario.LATER_REVERSAL;
            default -> Scenario.SUCCESS;
        };
    }
}
