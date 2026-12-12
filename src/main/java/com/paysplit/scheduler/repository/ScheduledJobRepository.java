package com.paysplit.scheduler.repository;

import com.paysplit.scheduler.entity.JobStatus;
import com.paysplit.scheduler.entity.JobType;
import com.paysplit.scheduler.entity.ScheduledJob;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ScheduledJobRepository extends JpaRepository<ScheduledJob, UUID> {
    Page<ScheduledJob> findByStatus(JobStatus status, Pageable pageable);
    List<ScheduledJob> findByAggregateIdOrderByCreatedAt(UUID aggregateId);
    List<ScheduledJob> findByTypeAndAggregateId(JobType type, UUID aggregateId);
    Optional<ScheduledJob> findByDedupKey(String dedupKey);
    long countByStatus(JobStatus status);
}
