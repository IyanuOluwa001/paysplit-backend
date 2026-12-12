package com.paysplit.payment.webhook;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "webhook_events")
public class WebhookEvent {
    @Id
    private UUID id;
    @Column(nullable = false)
    private String provider;
    @Column(nullable = false)
    private String eventId;
    @Column(nullable = false)
    private String eventType;
    @Column(nullable = false)
    private String reference;
    @Column(nullable = false)
    private String payload;
    @Column(nullable = false)
    private String status;
    private String note;
    @Column(nullable = false)
    private Instant receivedAt;
    private Instant processedAt;

    protected WebhookEvent() {}

    public void finish(String status, String note, Instant now) {
        this.status = status;
        this.note = note;
        this.processedAt = now;
    }

    public UUID getId() { return id; }
    public String getProvider() { return provider; }
    public String getEventId() { return eventId; }
    public String getEventType() { return eventType; }
    public String getReference() { return reference; }
    public String getPayload() { return payload; }
    public String getStatus() { return status; }
    public String getNote() { return note; }
    public Instant getReceivedAt() { return receivedAt; }
    public Instant getProcessedAt() { return processedAt; }
}
