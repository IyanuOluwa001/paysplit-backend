package com.paysplit.scheduler.dto;

import com.paysplit.scheduler.entity.JobStatus;
import com.paysplit.scheduler.entity.JobType;
import com.paysplit.scheduler.entity.ScheduledJob;
import java.time.Instant;
import java.util.UUID;

public record JobResponse(UUID id, JobType type, UUID aggregateId, String dedupKey, JobStatus status, int attempts,
                          int maxAttempts, Instant nextAttemptAt, String lockedBy, Instant lockedUntil,
                          String lastError, Instant createdAt, Instant updatedAt) {
    public static JobResponse from(ScheduledJob j) {
        return new JobResponse(j.getId(), j.getType(), j.getAggregateId(), j.getDedupKey(), j.getStatus(),
                j.getAttempts(), j.getMaxAttempts(), j.getNextAttemptAt(), j.getLockedBy(), j.getLockedUntil(),
                j.getLastError(), j.getCreatedAt(), j.getUpdatedAt());
    }
}
