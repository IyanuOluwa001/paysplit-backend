package com.paysplit.payment.service;

import com.paysplit.audit.service.AuditAction;
import com.paysplit.audit.service.AuditService;
import com.paysplit.common.BusinessRuleException;
import com.paysplit.common.NotFoundException;
import com.paysplit.destination.service.DestinationService;
import com.paysplit.execution.entity.AllocationStatus;
import com.paysplit.execution.service.ExecutionStatusService;
import com.paysplit.ledger.service.LedgerService;
import com.paysplit.payment.entity.Payment;
import com.paysplit.payment.entity.PaymentAttempt;
import com.paysplit.payment.entity.PaymentStatus;
import com.paysplit.payment.repository.PaymentAttemptRepository;
import com.paysplit.payment.repository.PaymentRepository;
import com.paysplit.scheduler.entity.JobType;
import com.paysplit.scheduler.service.JobService;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentService {
    private final PaymentRepository payments;
    private final PaymentAttemptRepository attempts;
    private final LedgerService ledger;
    private final ExecutionStatusService statuses;
    private final DestinationService destinations;
    private final JobService jobs;
    private final AuditService audit;
    private final Clock clock;

    public PaymentService(PaymentRepository payments, PaymentAttemptRepository attempts, LedgerService ledger,
                          ExecutionStatusService statuses, DestinationService destinations, JobService jobs,
                          AuditService audit, Clock clock) {
        this.payments = payments;
        this.attempts = attempts;
        this.ledger = ledger;
        this.statuses = statuses;
        this.destinations = destinations;
        this.jobs = jobs;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<Payment> list(UUID userId, PaymentStatus status, Pageable pageable) {
        return status == null ? payments.findByUserId(userId, pageable) : payments.findByUserIdAndStatus(userId, status, pageable);
    }

    @Transactional(readOnly = true)
    public Payment get(UUID userId, UUID id) {
        return payments.findByIdAndUserId(id, userId).orElseThrow(() -> new NotFoundException("Payment"));
    }

    @Transactional(readOnly = true)
    public List<PaymentAttempt> attempts(UUID userId, UUID id) {
        get(userId, id);
        return attempts.findByPaymentIdOrderByAttemptNo(id);
    }

    @Transactional(readOnly = true)
    public Page<Payment> manualReview(Pageable pageable) {
        return payments.findByManualReviewTrue(pageable);
    }

    /**
     * Retry a payment that FAILED for certain. Because the old reference is confirmed dead, a new reference
     * (generation) is safe; funds are reserved again from spendable.
     */
    @Transactional
    public Payment retry(UUID userId, UUID id) {
        get(userId, id);
        Payment p = payments.lockById(id).orElseThrow();
        if (p.getStatus() != PaymentStatus.FAILED) {
            throw new BusinessRuleException(HttpStatus.CONFLICT, "PAYMENT_NOT_RETRYABLE",
                    "Only a payment that has definitely failed can be retried (current status " + p.getStatus() + ")");
        }
        if (!destinations.isActive(p.getDestinationId())) {
            throw new BusinessRuleException("DESTINATION_INACTIVE", "Activate the destination before retrying");
        }
        p.startNewGeneration(clock.instant());
        ledger.reserveForPayment(p.getUserId(), p.getId(), p.getGeneration(), p.getAmount());
        statuses.updateAllocation(p.getAllocationId(), AllocationStatus.PENDING, "Retry requested");
        jobs.enqueue(JobType.PAYMENT_SUBMIT, p.getId(), "PAYMENT_SUBMIT:" + p.getId() + ":" + p.getGeneration(), Duration.ZERO);
        audit.record(userId, AuditAction.PAYMENT_RETRY_REQUESTED, "PAYMENT", p.getId(), "generation " + p.getGeneration());
        return p;
    }
}
