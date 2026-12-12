package com.paysplit.payment.service;

import com.paysplit.audit.service.AuditAction;
import com.paysplit.audit.service.AuditService;
import com.paysplit.ledger.service.LedgerService;
import com.paysplit.payment.entity.Payment;
import com.paysplit.payment.entity.PaymentStatus;
import com.paysplit.payment.repository.PaymentRepository;
import com.paysplit.scheduler.entity.JobType;
import com.paysplit.scheduler.service.JobService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Safety net. Webhooks can be lost and jobs can be delayed, so every few minutes we look for payments that
 * have been PENDING or UNKNOWN too long and ask the provider about them. Once a day we prove the ledger balances.
 */
@Service
public class ReconciliationService {
    private static final Logger log = LoggerFactory.getLogger(ReconciliationService.class);
    private final PaymentRepository payments;
    private final JobService jobs;
    private final LedgerService ledger;
    private final AuditService audit;
    private final ReconciliationProperties props;
    private final Clock clock;

    public ReconciliationService(PaymentRepository payments, JobService jobs, LedgerService ledger, AuditService audit,
                                 ReconciliationProperties props, Clock clock) {
        this.payments = payments;
        this.jobs = jobs;
        this.ledger = ledger;
        this.audit = audit;
        this.props = props;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${paysplit.reconciliation.interval-ms:60000}", initialDelay = 15000)
    public void scheduledSweep() {
        if (props.enabled()) {
            sweep();
        }
    }

    /** Enqueues a status check for each overdue payment. Returns how many were enqueued. */
    @Transactional
    public int sweep() {
        Instant now = clock.instant();
        List<Payment> overdue = payments.findOverdue(List.of(PaymentStatus.PENDING, PaymentStatus.UNKNOWN),
                now.minus(props.overdueAfter()));
        long bucket = now.getEpochSecond() / Math.max(60, props.overdueAfter().toSeconds());
        int n = 0;
        for (Payment p : overdue) {
            if (!p.isManualReview() && jobs.enqueue(JobType.PAYMENT_RECONCILE, p.getId(),
                    "PAYMENT_RECONCILE:" + p.getId() + ":sweep:" + bucket, Duration.ZERO)) {
                n++;
            }
        }
        if (n > 0) {
            log.info("Reconciliation sweep enqueued {} status checks", n);
        }
        return n;
    }

    @Scheduled(cron = "${paysplit.reconciliation.ledger-check-cron:0 0 2 * * *}", zone = "Africa/Lagos")
    public void scheduledLedgerCheck() {
        if (props.enabled()) {
            checkLedger();
        }
    }

    @Transactional
    public LedgerService.TrialBalance checkLedger() {
        LedgerService.TrialBalance tb = ledger.trialBalance();
        audit.record(null, tb.balanced() ? AuditAction.LEDGER_CHECK_PASSED : AuditAction.LEDGER_CHECK_FAILED, "LEDGER", null,
                "debits=" + tb.totalDebits() + " credits=" + tb.totalCredits());
        if (!tb.balanced()) {
            log.error("LEDGER OUT OF BALANCE: {}", tb);
        }
        return tb;
    }
}
