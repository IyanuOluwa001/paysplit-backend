package com.paysplit.scheduler.service;

import com.paysplit.audit.service.AuditAction;
import com.paysplit.audit.service.AuditService;
import com.paysplit.scheduler.entity.JobStatus;
import com.paysplit.scheduler.entity.JobType;
import com.paysplit.scheduler.entity.ScheduledJob;
import java.net.InetAddress;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Polls the job table. Because all state is in PostgreSQL, a restart (or Render waking the free
 * service from sleep) simply resumes: READY jobs are due, and expired leases are reclaimed.
 */
@Component
public class JobWorker {
    private static final Logger log = LoggerFactory.getLogger(JobWorker.class);
    private static final int BATCH = 25;

    private final JobService jobs;
    private final Map<JobType, JobHandler> handlers = new EnumMap<>(JobType.class);
    private final WorkerProperties props;
    private final AuditService audit;
    private final String workerId;

    public JobWorker(JobService jobs, List<JobHandler> handlerList, WorkerProperties props, AuditService audit) {
        this.jobs = jobs;
        this.props = props;
        this.audit = audit;
        handlerList.forEach(h -> handlers.put(h.type(), h));
        this.workerId = hostname() + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    @Scheduled(fixedDelayString = "${paysplit.worker.poll-interval-ms:2000}", initialDelay = 5000)
    public void poll() {
        if (props.enabled()) {
            runBatch(workerId, BATCH);
        }
    }

    /** Processes up to max due jobs; returns how many were run. Public for tests and admin use. */
    public int runBatch(String worker, int max) {
        int done = 0;
        while (done < max) {
            Optional<ScheduledJob> next = jobs.claim(worker);
            if (next.isEmpty()) {
                break;
            }
            execute(next.get(), worker);
            done++;
        }
        return done;
    }

    public int runUntilIdle() {
        int total = 0;
        int n;
        do {
            n = runBatch(workerId, BATCH);
            total += n;
        } while (n > 0 && total < 1000);
        return total;
    }

    void execute(ScheduledJob job, String worker) {
        JobHandler handler = handlers.get(job.getType());
        try {
            if (handler == null) {
                throw new IllegalStateException("No handler for " + job.getType());
            }
            handler.handle(job);
            jobs.complete(job.getId(), worker);
        } catch (Exception e) {
            log.warn("Job {} {} attempt {} failed: {}", job.getType(), job.getId(), job.getAttempts(), e.getMessage());
            JobStatus status = jobs.fail(job, worker, e.getClass().getSimpleName() + ": " + e.getMessage());
            if (status == JobStatus.DEAD) {
                audit.recordIndependently(null, AuditAction.JOB_DEAD, "JOB", job.getId(),
                        job.getType() + " " + job.getAggregateId() + ": " + e.getMessage());
                if (handler != null) {
                    try {
                        handler.onDead(job);
                    } catch (Exception inner) {
                        log.error("onDead failed for job {}", job.getId(), inner);
                    }
                }
            }
        }
    }

    public String workerId() {
        return workerId;
    }

    private static String hostname() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            return "worker";
        }
    }
}
