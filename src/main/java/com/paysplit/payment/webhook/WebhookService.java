package com.paysplit.payment.webhook;

import com.paysplit.common.BusinessRuleException;
import com.paysplit.payment.entity.Payment;
import com.paysplit.payment.provider.ProviderOutcome;
import com.paysplit.payment.provider.SimulatedPaymentProvider;
import com.paysplit.payment.repository.PaymentAttemptRepository;
import com.paysplit.payment.repository.PaymentRepository;
import com.paysplit.payment.service.PaymentOutcomeService;
import com.paysplit.scheduler.entity.JobType;
import com.paysplit.scheduler.entity.ScheduledJob;
import com.paysplit.scheduler.service.JobHandler;
import com.paysplit.scheduler.service.JobService;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Provider callbacks. Receiving is fast and does no business work: verify signature and timestamp,
 * store the event once (unique provider + event id = replay protection), enqueue a job, acknowledge.
 * The job applies it later; final payment states never move backwards, so late or out-of-order events are harmless.
 */
@Service
public class WebhookService implements JobHandler {
    public record Ack(boolean duplicate, UUID webhookEventId) {}

    private final WebhookProperties props;
    private final WebhookEventRepository events;
    private final PaymentRepository payments;
    private final PaymentAttemptRepository attempts;
    private final PaymentOutcomeService outcomes;
    private final JobService jobs;
    private final JdbcTemplate jdbc;
    private final JsonMapper json;
    private final Clock clock;

    public WebhookService(WebhookProperties props, WebhookEventRepository events, PaymentRepository payments,
                          PaymentAttemptRepository attempts, PaymentOutcomeService outcomes, JobService jobs,
                          JdbcTemplate jdbc, JsonMapper json, Clock clock) {
        this.props = props;
        this.events = events;
        this.payments = payments;
        this.attempts = attempts;
        this.outcomes = outcomes;
        this.jobs = jobs;
        this.jdbc = jdbc;
        this.json = json;
        this.clock = clock;
    }

    @Transactional
    public Ack receive(String rawBody, String timestampHeader, String signatureHeader) {
        if (props.secret() == null || props.secret().isBlank()) {
            throw new BusinessRuleException(HttpStatus.SERVICE_UNAVAILABLE, "WEBHOOK_NOT_CONFIGURED", "Webhook secret is not configured");
        }
        long ts;
        try {
            ts = Long.parseLong(timestampHeader);
        } catch (NumberFormatException | NullPointerException e) {
            throw unauthorized("Missing or invalid timestamp");
        }
        Instant now = clock.instant();
        if (Math.abs(now.getEpochSecond() - ts) > props.tolerance().toSeconds()) {
            throw unauthorized("Timestamp outside the allowed window");
        }
        if (!WebhookSigner.matches(WebhookSigner.sign(props.secret(), ts, rawBody), signatureHeader)) {
            throw unauthorized("Invalid signature");
        }
        WebhookPayload payload;
        try {
            payload = json.readValue(rawBody, WebhookPayload.class);
        } catch (RuntimeException e) {
            throw new BusinessRuleException(HttpStatus.BAD_REQUEST, "INVALID_WEBHOOK_BODY", "Body is not a valid event");
        }
        if (payload.eventId() == null || payload.reference() == null || payload.type() == null
                || !List.of("PAYMENT_SUCCEEDED", "PAYMENT_FAILED", "PAYMENT_REVERSED").contains(payload.type())) {
            throw new BusinessRuleException(HttpStatus.BAD_REQUEST, "INVALID_WEBHOOK_BODY", "eventId, type and reference are required");
        }
        UUID id = UUID.randomUUID();
        int inserted = jdbc.update("""
                INSERT INTO webhook_events (id, provider, event_id, event_type, reference, payload, status, received_at)
                VALUES (?, ?, ?, ?, ?, ?, 'RECEIVED', ?) ON CONFLICT (provider, event_id) DO NOTHING
                """, id, SimulatedPaymentProvider.NAME, payload.eventId(), payload.type(), payload.reference(), rawBody,
                Timestamp.from(now));
        if (inserted == 0) {
            return new Ack(true, events.findByProviderAndEventId(SimulatedPaymentProvider.NAME, payload.eventId())
                    .map(WebhookEvent::getId).orElse(null));
        }
        jobs.enqueue(JobType.WEBHOOK_PROCESS, id, "WEBHOOK_PROCESS:" + id, Duration.ZERO);
        return new Ack(false, id);
    }

    @Override
    public JobType type() {
        return JobType.WEBHOOK_PROCESS;
    }

    @Override
    @Transactional
    public void handle(ScheduledJob job) {
        WebhookEvent e = events.findById(job.getAggregateId()).orElseThrow();
        if (!"RECEIVED".equals(e.getStatus())) {
            return;
        }
        Optional<Payment> current = payments.findByIdempotencyKey(e.getReference());
        if (current.isEmpty()) {
            boolean oldGeneration = attempts.findFirstByIdempotencyKey(e.getReference()).isPresent();
            e.finish("IGNORED", oldGeneration ? "Reference of an earlier, already failed generation" : "Unknown reference",
                    clock.instant());
            return;
        }
        Payment p = payments.lockById(current.get().getId()).orElseThrow();
        String before = p.getStatus().name();
        switch (e.getEventType()) {
            case "PAYMENT_SUCCEEDED" -> outcomes.apply(p, ProviderOutcome.SUCCESS, "COMPLETED", null);
            case "PAYMENT_FAILED" -> outcomes.apply(p, ProviderOutcome.FAILED_PERMANENT, "PROVIDER_FAILED", "Reported failed by provider webhook");
            case "PAYMENT_REVERSED" -> outcomes.reverse(p, "Reversed by provider");
            default -> { }
        }
        boolean changed = !before.equals(p.getStatus().name());
        e.finish(changed ? "PROCESSED" : "IGNORED", before + " -> " + p.getStatus(), clock.instant());
    }

    private static BusinessRuleException unauthorized(String why) {
        return new BusinessRuleException(HttpStatus.UNAUTHORIZED, "INVALID_WEBHOOK", why);
    }
}
