package com.paysplit.payment.service;

import com.paysplit.scheduler.entity.JobType;
import com.paysplit.scheduler.entity.ScheduledJob;
import com.paysplit.scheduler.service.JobHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PaymentJobHandlers {

    @Bean
    JobHandler paymentSubmitHandler(PaymentProcessor processor) {
        return new JobHandler() {
            public JobType type() { return JobType.PAYMENT_SUBMIT; }
            public void handle(ScheduledJob job) { processor.submit(job.getAggregateId()); }
            public void onDead(ScheduledJob job) {
                processor.giveUp(job.getAggregateId(), "Provider kept failing temporarily; retries exhausted");
            }
        };
    }

    @Bean
    JobHandler paymentReconcileHandler(PaymentProcessor processor) {
        return new JobHandler() {
            public JobType type() { return JobType.PAYMENT_RECONCILE; }
            public void handle(ScheduledJob job) { processor.reconcile(job.getAggregateId()); }
            public void onDead(ScheduledJob job) {
                processor.giveUp(job.getAggregateId(), "Status checks kept failing; retries exhausted");
            }
        };
    }
}
