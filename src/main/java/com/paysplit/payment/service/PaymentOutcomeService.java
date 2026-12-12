package com.paysplit.payment.service;

import com.paysplit.audit.service.AuditAction;
import com.paysplit.audit.service.AuditService;
import com.paysplit.execution.entity.AllocationStatus;
import com.paysplit.execution.service.ExecutionStatusService;
import com.paysplit.ledger.service.LedgerService;
import com.paysplit.payment.entity.Payment;
import com.paysplit.payment.entity.PaymentStatus;
import com.paysplit.payment.provider.ProviderOutcome;
import com.paysplit.scheduler.entity.JobType;
import com.paysplit.scheduler.service.JobService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Applies a provider outcome to a payment that the caller has already row-locked.
 * The single place where payment state, allocation state, journals and follow-up jobs change together.
 *
 * Money rules: settlement journal only on a confirmed SUCCESS; funds released only on a confirmed failure;
 * an UNKNOWN or PENDING payment keeps its funds reserved. Final states never go backwards.
 */
@Service
public class PaymentOutcomeService {
    private static final Logger log = LoggerFactory.getLogger(PaymentOutcomeService.class);
    public static final Duration RECONCILE_DELAY = Duration.ofSeconds(30);
    public static final int MAX_STATUS_CHECKS = 10;

    private final LedgerService ledger;
    private final ExecutionStatusService statuses;
    private final JobService jobs;
    private final AuditService audit;
    private final Clock clock;

    public PaymentOutcomeService(LedgerService ledger, ExecutionStatusService statuses, JobService jobs,
                                 AuditService audit, Clock clock) {
        this.ledger = ledger;
        this.statuses = statuses;
        this.jobs = jobs;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void apply(Payment p, ProviderOutcome outcome, String code, String message) {
        Instant now = clock.instant();
        if (p.getStatus().isFinal()) {
            log.info("Ignoring {} for payment {} already {}", outcome, p.getId(), p.getStatus());
            return;
        }
        switch (outcome) {
            case SUCCESS -> succeed(p, now);
            case FAILED_PERMANENT -> failAndRelease(p, code == null ? "PROVIDER_REJECTED" : code, message, now);
            case PENDING -> {
                p.moveTo(PaymentStatus.PENDING, now);
                statuses.updateAllocation(p.getAllocationId(), AllocationStatus.PENDING, "Provider is processing");
                scheduleReconcile(p);
            }
            case FAILED_TEMPORARY -> {
                // Confirmed: nothing moved. Back to CREATED so the retried job re-sends with the SAME reference.
                p.moveTo(PaymentStatus.CREATED, now);
                statuses.updateAllocation(p.getAllocationId(), AllocationStatus.PENDING, "Temporary provider failure, retrying");
            }
            case NOT_FOUND -> {
                // Provider never received it (e.g. our request was lost). Re-send with the same reference.
                p.moveTo(PaymentStatus.CREATED, now);
                statuses.updateAllocation(p.getAllocationId(), AllocationStatus.PENDING, "Provider had no record; re-sending");
                jobs.enqueue(JobType.PAYMENT_SUBMIT, p.getId(),
                        "PAYMENT_SUBMIT:" + p.getId() + ":" + p.getGeneration() + ":resend:" + p.getAttemptCount(), Duration.ZERO);
            }
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void markUnknown(Payment p, String why) {
        if (p.getStatus().isFinal()) return;
        p.moveTo(PaymentStatus.UNKNOWN, clock.instant());
        statuses.updateAllocation(p.getAllocationId(), AllocationStatus.UNKNOWN, why);
        audit.record(null, AuditAction.PAYMENT_UNKNOWN, "PAYMENT", p.getId(), why);
        scheduleReconcile(p);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void scheduleReconcile(Payment p) {
        if (p.getAttemptCount() >= MAX_STATUS_CHECKS + 5) {
            flagForManualReview(p, "Outcome still unknown after " + p.getAttemptCount() + " provider calls");
            return;
        }
        jobs.enqueue(JobType.PAYMENT_RECONCILE, p.getId(), "PAYMENT_RECONCILE:" + p.getId() + ":" + p.getGeneration()
                + ":" + p.getAttemptCount(), RECONCILE_DELAY);
    }

    /** Funds stay reserved: we cannot know if the money left, so a human must decide. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void flagForManualReview(Payment p, String reason) {
        p.flagForManualReview(reason, clock.instant());
        audit.record(null, AuditAction.PAYMENT_MANUAL_REVIEW, "PAYMENT", p.getId(), reason);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void reverse(Payment p, String reason) {
        Instant now = clock.instant();
        if (p.getStatus() == PaymentStatus.REVERSED) return;
        if (!p.getStatus().isFinal()) {
            succeed(p, now); // reversal arrived before the success notice: it must have succeeded first
        }
        if (p.getStatus() != PaymentStatus.SUCCESSFUL) {
            log.info("Ignoring reversal for payment {} in {}", p.getId(), p.getStatus());
            return;
        }
        ledger.reversePayment(p.getUserId(), p.getId(), p.getAmount());
        p.moveTo(PaymentStatus.REVERSED, now);
        statuses.updateAllocation(p.getAllocationId(), AllocationStatus.REVERSED, reason);
        audit.record(null, AuditAction.PAYMENT_REVERSED, "PAYMENT", p.getId(), reason);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelUnsent(Payment p, String code, String reason, AllocationStatus allocationStatus) {
        Instant now = clock.instant();
        ledger.releasePayment(p.getUserId(), p.getId(), p.getGeneration(), p.getAmount(), reason);
        p.fail(code, reason, now);
        statuses.updateAllocation(p.getAllocationId(), allocationStatus, reason);
        audit.record(null, AuditAction.PAYMENT_CANCELLED, "PAYMENT", p.getId(), reason);
    }

    private void succeed(Payment p, Instant now) {
        ledger.settlePayment(p.getUserId(), p.getId(), p.getAmount());
        p.moveTo(PaymentStatus.SUCCESSFUL, now);
        statuses.updateAllocation(p.getAllocationId(), AllocationStatus.SUCCESSFUL, null);
        audit.record(null, AuditAction.PAYMENT_SUCCEEDED, "PAYMENT", p.getId(), p.getAmount() + " NGN");
    }

    private void failAndRelease(Payment p, String code, String message, Instant now) {
        ledger.releasePayment(p.getUserId(), p.getId(), p.getGeneration(), p.getAmount(), code);
        p.fail(code, message, now);
        statuses.updateAllocation(p.getAllocationId(), AllocationStatus.FAILED, message == null ? code : message);
        audit.record(null, AuditAction.PAYMENT_FAILED, "PAYMENT", p.getId(), code);
    }
}
