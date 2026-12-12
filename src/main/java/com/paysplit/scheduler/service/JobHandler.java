package com.paysplit.scheduler.service;

import com.paysplit.scheduler.entity.JobType;
import com.paysplit.scheduler.entity.ScheduledJob;

/**
 * Runs one job type. A handler must be idempotent: after a crash the same job can run again,
 * so it re-reads state and does nothing if the work is already done.
 * Throwing means "failed, retry with backoff"; returning normally means "done".
 */
public interface JobHandler {
    JobType type();

    void handle(ScheduledJob job) throws Exception;

    /** Called once when the job runs out of attempts. */
    default void onDead(ScheduledJob job) {}
}
