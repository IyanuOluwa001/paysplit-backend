package com.paysplit.payment.service;

import com.paysplit.ledger.service.LedgerService;
import com.paysplit.payment.entity.Payment;
import com.paysplit.payment.repository.PaymentRepository;
import com.paysplit.scheduler.entity.JobType;
import com.paysplit.scheduler.service.JobService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the payment for an external allocation, inside the execution's transaction:
 * payment row + funds reserved (spendable -> reserved) + PAYMENT_SUBMIT job, all or nothing.
 * The provider is NOT called here; the worker does that later, outside any transaction.
 */
@Service
public class PaymentCreator {
    private final PaymentRepository payments;
    private final LedgerService ledger;
    private final JobService jobs;
    private final Clock clock;

    public PaymentCreator(PaymentRepository payments, LedgerService ledger, JobService jobs, Clock clock) {
        this.payments = payments;
        this.ledger = ledger;
        this.jobs = jobs;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Payment create(UUID allocationId, UUID executionId, UUID userId, UUID destinationId, BigDecimal amount) {
        Payment p = payments.saveAndFlush(new Payment(allocationId, executionId, userId, destinationId, amount, clock.instant()));
        ledger.reserveForPayment(userId, p.getId(), p.getGeneration(), amount);
        jobs.enqueue(JobType.PAYMENT_SUBMIT, p.getId(), "PAYMENT_SUBMIT:" + p.getId() + ":" + p.getGeneration(), Duration.ZERO);
        return p;
    }
}
