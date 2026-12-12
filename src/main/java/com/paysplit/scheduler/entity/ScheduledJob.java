package com.paysplit.scheduler.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Read model of a job row. All state changes go through JobService's SQL so they are atomic. */
@Entity
@Table(name = "scheduled_jobs")
public class ScheduledJob {
    @Id
    private UUID id;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private JobType type;
    @Column(nullable = false)
    private UUID aggregateId;
    @Column(nullable = false)
    private String dedupKey;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private JobStatus status;
    private int attempts;
    private int maxAttempts;
    @Column(nullable = false)
    private Instant nextAttemptAt;
    private String lockedBy;
    private Instant lockedUntil;
    private String lastError;
    @Column(nullable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant updatedAt;

    protected ScheduledJob() {}

    public ScheduledJob(UUID id, JobType type, UUID aggregateId, String dedupKey, JobStatus status, int attempts,
                        int maxAttempts, Instant nextAttemptAt, String lockedBy, Instant lockedUntil, String lastError,
                        Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.type = type;
        this.aggregateId = aggregateId;
        this.dedupKey = dedupKey;
        this.status = status;
        this.attempts = attempts;
        this.maxAttempts = maxAttempts;
        this.nextAttemptAt = nextAttemptAt;
        this.lockedBy = lockedBy;
        this.lockedUntil = lockedUntil;
        this.lastError = lastError;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public UUID getId() { return id; }
    public JobType getType() { return type; }
    public UUID getAggregateId() { return aggregateId; }
    public String getDedupKey() { return dedupKey; }
    public JobStatus getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public int getMaxAttempts() { return maxAttempts; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public String getLockedBy() { return lockedBy; }
    public Instant getLockedUntil() { return lockedUntil; }
    public String getLastError() { return lastError; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
