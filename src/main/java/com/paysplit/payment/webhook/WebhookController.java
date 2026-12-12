package com.paysplit.payment.webhook;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Provider webhooks")
@SecurityRequirements
@RequestMapping("/api/v1/webhooks/provider")
public class WebhookController {
    public static final String TIMESTAMP = "X-PaySplit-Timestamp";
    public static final String SIGNATURE = "X-PaySplit-Signature";
    private final WebhookService webhooks;

    public WebhookController(WebhookService webhooks) {
        this.webhooks = webhooks;
    }

    @PostMapping(consumes = "application/json")
    @Operation(summary = "Payment provider callback",
            description = "Authenticated by HMAC-SHA256 over `timestamp + \".\" + rawBody` in " + SIGNATURE
                    + " (`sha256=<hex>`), with " + TIMESTAMP + " (epoch seconds) within 5 minutes. "
                    + "Each eventId is accepted once. Returns 202 quickly; processing happens in the background.")
    public ResponseEntity<WebhookService.Ack> receive(@RequestBody String rawBody,
                                                      @RequestHeader(value = TIMESTAMP, required = false) String timestamp,
                                                      @RequestHeader(value = SIGNATURE, required = false) String signature) {
        WebhookService.Ack ack = webhooks.receive(rawBody, timestamp, signature);
        return ResponseEntity.accepted().body(ack);
    }
}
