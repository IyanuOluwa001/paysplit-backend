package com.paysplit.scheduler.service;

import com.paysplit.scheduler.entity.JobStatus;
import com.paysplit.scheduler.entity.JobType;
import com.paysplit.scheduler.entity.ScheduledJob;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Database-backed job queue (transactional outbox).
 *
 * enqueue() joins the caller's transaction: the job exists if and only if the business change committed.
 * claim() uses SELECT ... FOR UPDATE SKIP LOCKED in its own short transaction, so concurrent workers each
 * get a different job and never wait on each other. A claimed job carries a lease (locked_until); if the
 * worker dies, the lease expires and another worker picks the job up again.
 */
@Service
public class JobService {
    private final JdbcTemplate jdbc;
    private final WorkerProperties props;
    private final Clock clock;

    public JobService(JdbcTemplate jdbc, WorkerProperties props, Clock clock) {
        this.jdbc = jdbc;
        this.props = props;
        this.clock = clock;
    }

    /** Returns false if a job with this dedup key already exists (nothing is inserted). */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean enqueue(JobType type, UUID aggregateId, String dedupKey, Duration delay) {
        Instant now = clock.instant();
        return jdbc.update("""
                INSERT INTO scheduled_jobs (id, type, aggregate_id, dedup_key, status, attempts, max_attempts,
                                            next_attempt_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, 'READY', 0, ?, ?, ?, ?)
                ON CONFLICT (dedup_key) DO NOTHING
                """, UUID.randomUUID(), type.name(), aggregateId, dedupKey, props.maxAttempts(),
                Timestamp.from(now.plus(delay)), Timestamp.from(now), Timestamp.from(now)) == 1;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<ScheduledJob> claim(String workerId) {
        Instant now = clock.instant();
        List<ScheduledJob> rows = jdbc.query("""
                UPDATE scheduled_jobs SET status = 'PROCESSING', locked_by = ?, locked_until = ?,
                       attempts = attempts + 1, updated_at = ?
                WHERE id = (
                    SELECT id FROM scheduled_jobs
                    WHERE (status = 'READY' AND next_attempt_at <= ?)
                       OR (status = 'PROCESSING' AND locked_until < ?)
                    ORDER BY next_attempt_at
                    FOR UPDATE SKIP LOCKED
                    LIMIT 1)
                RETURNING *
                """, JobService::map, workerId, Timestamp.from(now.plus(props.lease())), Timestamp.from(now),
                Timestamp.from(now), Timestamp.from(now));
        return rows.stream().findFirst();
    }

    /** Only the current lease holder may finish a job (a worker whose lease expired is ignored). */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean complete(UUID jobId, String workerId) {
        return jdbc.update("""
                UPDATE scheduled_jobs SET status = 'COMPLETED', locked_by = NULL, locked_until = NULL, updated_at = ?
                WHERE id = ? AND status = 'PROCESSING' AND locked_by = ?
                """, Timestamp.from(clock.instant()), jobId, workerId) == 1;
    }

    /** Schedules the next try with backoff, or marks DEAD after max attempts. Returns the new status. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public JobStatus fail(ScheduledJob job, String workerId, String error) {
        Instant now = clock.instant();
        boolean dead = job.getAttempts() >= job.getMaxAttempts();
        String message = error == null ? "error" : error.substring(0, Math.min(error.length(), 1000));
        int updated = jdbc.update("""
                UPDATE scheduled_jobs SET status = ?, next_attempt_at = ?, last_error = ?, locked_by = NULL,
                       locked_until = NULL, updated_at = ?
                WHERE id = ? AND status = 'PROCESSING' AND locked_by = ?
                """, dead ? "DEAD" : "READY", Timestamp.from(now.plus(props.backoffAfter(job.getAttempts()))),
                message, Timestamp.from(now), job.getId(), workerId);
        if (updated == 0) {
            return JobStatus.PROCESSING; // lease lost; the new holder decides
        }
        return dead ? JobStatus.DEAD : JobStatus.READY;
    }

    @Transactional
    public boolean requeue(UUID jobId) {
        Instant now = clock.instant();
        return jdbc.update("""
                UPDATE scheduled_jobs SET status = 'READY', attempts = 0, next_attempt_at = ?, last_error = NULL,
                       updated_at = ? WHERE id = ? AND status = 'DEAD'
                """, Timestamp.from(now), Timestamp.from(now), jobId) == 1;
    }

    static ScheduledJob map(ResultSet rs, int row) throws SQLException {
        return new ScheduledJob(rs.getObject("id", UUID.class), JobType.valueOf(rs.getString("type")),
                rs.getObject("aggregate_id", UUID.class), rs.getString("dedup_key"),
                JobStatus.valueOf(rs.getString("status")), rs.getInt("attempts"), rs.getInt("max_attempts"),
                instant(rs, "next_attempt_at"), rs.getString("locked_by"), instant(rs, "locked_until"),
                rs.getString("last_error"), instant(rs, "created_at"), instant(rs, "updated_at"));
    }

    private static Instant instant(ResultSet rs, String col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toInstant();
    }
}
