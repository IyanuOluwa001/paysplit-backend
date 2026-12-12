package com.paysplit.payment.service;

import com.paysplit.destination.service.AccountCrypto;
import com.paysplit.destination.service.DestinationService;
import com.paysplit.execution.entity.AllocationStatus;
import com.paysplit.execution.service.ExecutionStatusService;
import com.paysplit.payment.entity.AttemptKind;
import com.paysplit.payment.entity.Payment;
import com.paysplit.payment.entity.PaymentAttempt;
import com.paysplit.payment.entity.PaymentStatus;
import com.paysplit.payment.provider.PaymentInstruction;
import com.paysplit.payment.provider.PaymentProvider;
import com.paysplit.payment.provider.ProviderOutcome;
import com.paysplit.payment.provider.ProviderResponse;
import com.paysplit.payment.provider.ProviderTimeoutException;
import com.paysplit.payment.repository.PaymentAttemptRepository;
import com.paysplit.payment.repository.PaymentRepository;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Sends payments and checks their status. Each provider call follows three steps, and NO database
 * transaction is open while the provider is being called (a rollback cannot undo a bank transfer,
 * and a slow provider must not hold row locks):
 *
 *   1. short transaction: lock the payment, check it still needs work, write the attempt row, mark PROCESSING
 *   2. call the provider, outside any transaction
 *   3. short transaction: store the outcome, post journals, update statuses, schedule follow-ups
 *
 * If the process dies between 1 and 3, the payment is left PROCESSING with an open attempt. The job's lease
 * expires, the job runs again, sees PROCESSING and treats the outcome as UNKNOWN: it asks the provider
 * instead of sending again.
 */
@Service
public class PaymentProcessor {
    private final PaymentRepository payments;
    private final PaymentAttemptRepository attempts;
    private final PaymentOutcomeService outcomes;
    private final ExecutionStatusService statuses;
    private final DestinationService destinations;
    private final AccountCrypto crypto;
    private final PaymentProvider provider;
    private final TransactionTemplate tx;
    private final Clock clock;

    public PaymentProcessor(PaymentRepository payments, PaymentAttemptRepository attempts, PaymentOutcomeService outcomes,
                            ExecutionStatusService statuses, DestinationService destinations, AccountCrypto crypto,
                            PaymentProvider provider, TransactionTemplate tx, Clock clock) {
        this.payments = payments;
        this.attempts = attempts;
        this.outcomes = outcomes;
        this.statuses = statuses;
        this.destinations = destinations;
        this.crypto = crypto;
        this.provider = provider;
        this.tx = tx;
        this.clock = clock;
    }

    private record Call(UUID attemptId, PaymentInstruction instruction) {}

    public void submit(UUID paymentId) {
        // ---- step 1 ----
        Call call = tx.execute(status -> {
            Payment p = payments.lockById(paymentId).orElseThrow();
            switch (p.getStatus()) {
                case SUCCESSFUL, FAILED, REVERSED, PENDING, UNKNOWN -> {
                    return null; // final, or already with the provider: reconciliation owns it
                }
                case PROCESSING -> {
                    // A previous attempt died mid-call. We do not know what the provider did: never resend blindly.
                    attempts.findByPaymentIdOrderByAttemptNo(paymentId).stream()
                            .filter(a -> a.getFinishedAt() == null)
                            .forEach(a -> a.finish("INTERRUPTED", null, "Worker stopped during provider call", clock.instant()));
                    outcomes.markUnknown(p, "Interrupted during provider call; checking status");
                    return null;
                }
                default -> { /* CREATED: send it */ }
            }
            if (!destinations.isActive(p.getDestinationId())) {
                outcomes.cancelUnsent(p, "DESTINATION_INACTIVE",
                        "Destination was deactivated before the payment was sent", AllocationStatus.SKIPPED);
                return null;
            }
            ExecutionStatusService.PayoutTarget target = statuses.payoutTarget(p.getAllocationId());
            PaymentAttempt a = attempts.save(new PaymentAttempt(p.getId(), p.nextAttemptNo(), AttemptKind.INITIATE,
                    p.getIdempotencyKey(), clock.instant()));
            p.moveTo(PaymentStatus.PROCESSING, clock.instant());
            statuses.updateAllocation(p.getAllocationId(), AllocationStatus.PROCESSING, null);
            return new Call(a.getId(), new PaymentInstruction(p.getIdempotencyKey(), p.getAmount(), p.getCurrency(),
                    target.institutionCode(), crypto.decrypt(target.accountNumberEncrypted()), target.accountName()));
        });
        if (call == null) {
            return;
        }

        // ---- step 2: outside any transaction ----
        ProviderResponse response;
        String timeout = null;
        try {
            response = provider.initiatePayment(call.instruction());
        } catch (ProviderTimeoutException e) {
            response = null;
            timeout = e.getMessage();
        } catch (RuntimeException e) {
            response = null; // unexpected error after the request may have left: treat as unknown
            timeout = e.getClass().getSimpleName() + ": " + e.getMessage();
        }

        // ---- step 3 ----
        ProviderResponse r = response;
        String t = timeout;
        ProviderOutcome applied = tx.execute(status -> {
            Payment p = payments.lockById(paymentId).orElseThrow();
            PaymentAttempt a = attempts.findById(call.attemptId()).orElseThrow();
            if (r == null) {
                a.finish("TIMEOUT", null, t, clock.instant());
                outcomes.markUnknown(p, "Provider timeout or error: outcome unknown");
                return null;
            }
            a.finish(r.outcome().name(), r.providerStatus(), r.message(), clock.instant());
            outcomes.apply(p, r.outcome(), r.providerStatus(), r.message());
            return r.outcome();
        });
        if (applied == ProviderOutcome.FAILED_TEMPORARY) {
            throw new TemporaryProviderFailureException("Provider temporarily unavailable for payment " + paymentId);
        }
    }

    public void reconcile(UUID paymentId) {
        // ---- step 1 ----
        record Query(UUID attemptId, String reference) {}
        Query q = tx.execute(status -> {
            Payment p = payments.lockById(paymentId).orElseThrow();
            if (p.getStatus() != PaymentStatus.PENDING && p.getStatus() != PaymentStatus.UNKNOWN) {
                return null;
            }
            p.checked(clock.instant());
            PaymentAttempt a = attempts.save(new PaymentAttempt(p.getId(), p.nextAttemptNo(), AttemptKind.STATUS_QUERY,
                    p.getIdempotencyKey(), clock.instant()));
            return new Query(a.getId(), p.getIdempotencyKey());
        });
        if (q == null) {
            return;
        }
        // ---- step 2 ----
        ProviderResponse response;
        String error = null;
        try {
            response = provider.reconcilePayment(q.reference());
        } catch (ProviderTimeoutException | RuntimeException e) {
            response = null;
            error = e.getMessage();
        }
        // ---- step 3 ----
        ProviderResponse r = response;
        String err = error;
        tx.executeWithoutResult(status -> {
            Payment p = payments.lockById(paymentId).orElseThrow();
            PaymentAttempt a = attempts.findById(q.attemptId()).orElseThrow();
            if (r == null) {
                a.finish("TIMEOUT", null, err, clock.instant());
                outcomes.scheduleReconcile(p); // still unknown: ask again later, never resend
                return;
            }
            a.finish(r.outcome().name(), r.providerStatus(), r.message(), clock.instant());
            if (r.outcome() == ProviderOutcome.PENDING) {
                outcomes.scheduleReconcile(p);
            } else if (r.outcome() == ProviderOutcome.FAILED_TEMPORARY) {
                outcomes.scheduleReconcile(p);
            } else {
                outcomes.apply(p, r.outcome(), r.providerStatus(), r.message());
            }
        });
    }

    /** Called when a submit job runs out of retries: keep the funds reserved and ask a human. */
    public void giveUp(UUID paymentId, String reason) {
        tx.executeWithoutResult(status -> {
            Payment p = payments.lockById(paymentId).orElseThrow();
            if (!p.getStatus().isFinal()) {
                outcomes.flagForManualReview(p, reason);
            }
        });
    }
}
