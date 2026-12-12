package com.paysplit.payment.controller;

import com.paysplit.common.BusinessRuleException;
import com.paysplit.common.NotFoundException;
import com.paysplit.income.service.SandboxProperties;
import com.paysplit.payment.entity.Payment;
import com.paysplit.payment.provider.SimulatedPaymentProvider;
import com.paysplit.payment.repository.PaymentRepository;
import com.paysplit.payment.webhook.WebhookProperties;
import com.paysplit.payment.webhook.WebhookService;
import com.paysplit.payment.webhook.WebhookSigner;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Lets a demo play the bank's side: send signed webhooks (also duplicates) and reverse transfers. */
@RestController
@Tag(name = "Sandbox")
@RequestMapping("/api/v1/sandbox/provider/payments")
public class SandboxProviderController {
    private final PaymentRepository payments;
    private final SimulatedPaymentProvider simulator;
    private final WebhookService webhooks;
    private final WebhookProperties webhookProps;
    private final SandboxProperties sandbox;
    private final Clock clock;

    public SandboxProviderController(PaymentRepository payments, SimulatedPaymentProvider simulator, WebhookService webhooks,
                                     WebhookProperties webhookProps, SandboxProperties sandbox, Clock clock) {
        this.payments = payments;
        this.simulator = simulator;
        this.webhooks = webhooks;
        this.webhookProps = webhookProps;
        this.sandbox = sandbox;
        this.clock = clock;
    }

    @PostMapping("/{paymentId}/webhook")
    @Operation(summary = "Simulator sends a signed webhook for a payment (ADMIN/SYSTEM)",
            description = "type: PAYMENT_SUCCEEDED, PAYMENT_FAILED or PAYMENT_REVERSED. times > 1 re-delivers the same event (duplicate callback).")
    public List<WebhookService.Ack> webhook(@PathVariable UUID paymentId, @RequestParam String type,
                                            @RequestParam(defaultValue = "1") int times) {
        Payment p = payment(paymentId);
        return deliver(p.getIdempotencyKey(), type, Math.min(Math.max(times, 1), 5));
    }

    @PostMapping("/{paymentId}/reverse")
    @Operation(summary = "Simulator reverses a successful transfer and notifies PaySplit (ADMIN/SYSTEM)")
    public List<WebhookService.Ack> reverse(@PathVariable UUID paymentId) {
        Payment p = payment(paymentId);
        if (!simulator.reverse(p.getIdempotencyKey())) {
            throw new BusinessRuleException(HttpStatus.CONFLICT, "NOT_REVERSIBLE", "The simulator has no successful transfer to reverse");
        }
        return deliver(p.getIdempotencyKey(), "PAYMENT_REVERSED", 1);
    }

    private List<WebhookService.Ack> deliver(String reference, String type, int times) {
        String body = "{\"eventId\":\"evt-" + UUID.randomUUID() + "\",\"type\":\"" + type.replaceAll("[^A-Z_]", "")
                + "\",\"reference\":\"" + reference + "\"}";
        List<WebhookService.Ack> acks = new ArrayList<>();
        for (int i = 0; i < times; i++) {
            long ts = clock.instant().getEpochSecond();
            acks.add(webhooks.receive(body, String.valueOf(ts), WebhookSigner.sign(webhookProps.secret(), ts, body)));
        }
        return acks;
    }

    private Payment payment(UUID id) {
        if (!sandbox.enabled()) {
            throw new BusinessRuleException(HttpStatus.NOT_FOUND, "SANDBOX_DISABLED", "The sandbox is disabled");
        }
        return payments.findById(id).orElseThrow(() -> new NotFoundException("Payment"));
    }
}
