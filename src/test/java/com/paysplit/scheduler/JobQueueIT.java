package com.paysplit.scheduler;

import static org.assertj.core.api.Assertions.assertThat;

import com.paysplit.scheduler.entity.JobStatus;
import com.paysplit.scheduler.entity.JobType;
import com.paysplit.scheduler.entity.ScheduledJob;
import com.paysplit.scheduler.repository.ScheduledJobRepository;
import com.paysplit.scheduler.service.JobService;
import com.paysplit.support.IntegrationTest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

class JobQueueIT extends IntegrationTest {
    @Autowired JobService jobs;
    @Autowired ScheduledJobRepository repo;
    @Autowired TransactionTemplate tx;

    @BeforeEach
    void drain() {
        // park every job other tests may have left, so claims below only see this test's jobs
        jdbc.update("UPDATE scheduled_jobs SET status = 'COMPLETED' WHERE status IN ('READY','PROCESSING')");
    }

    private UUID enqueue(String key) {
        UUID agg = UUID.randomUUID();
        tx.executeWithoutResult(s -> jobs.enqueue(JobType.WEBHOOK_PROCESS, agg, key, Duration.ZERO));
        return agg;
    }

    @Test
    void duplicateDedupKeyIsRefused() {
        String key = "TEST:" + UUID.randomUUID();
        enqueue(key);
        Boolean second = tx.execute(s -> jobs.enqueue(JobType.WEBHOOK_PROCESS, UUID.randomUUID(), key, Duration.ZERO));
        assertThat(second).isFalse();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM scheduled_jobs WHERE dedup_key = ?", Integer.class, key)).isEqualTo(1);
    }

    @Test
    void parallelWorkersNeverClaimTheSameJob() throws Exception {
        for (int i = 0; i < 30; i++) enqueue("PAR:" + UUID.randomUUID());
        ExecutorService pool = Executors.newFixedThreadPool(4);
        List<UUID> claimed = Collections.synchronizedList(new ArrayList<>());
        List<Future<?>> fs = new ArrayList<>();
        for (int w = 0; w < 4; w++) {
            String worker = "w" + w;
            fs.add(pool.submit(() -> {
                Optional<ScheduledJob> j;
                while ((j = jobs.claim(worker)).isPresent()) claimed.add(j.get().getId());
            }));
        }
        for (Future<?> f : fs) f.get();
        pool.shutdown();
        Set<UUID> unique = new HashSet<>(claimed);
        assertThat(claimed).hasSize(30);
        assertThat(unique).hasSize(30);
    }

    @Test
    void expiredLeaseIsRecoveredAfterACrash() {
        enqueue("CRASH:" + UUID.randomUUID());
        ScheduledJob first = jobs.claim("crashed-worker").orElseThrow();
        assertThat(jobs.claim("other")).isEmpty(); // lease still held
        clock.advance(Duration.ofMinutes(3));      // lease is 2 minutes
        ScheduledJob recovered = jobs.claim("other").orElseThrow();
        assertThat(recovered.getId()).isEqualTo(first.getId());
        assertThat(recovered.getAttempts()).isEqualTo(2);
        assertThat(jobs.complete(first.getId(), "crashed-worker")).isFalse(); // the old worker lost its lease
        assertThat(jobs.complete(first.getId(), "other")).isTrue();
    }

    @Test
    void failuresBackOffThenDeadLetter() {
        enqueue("FAIL:" + UUID.randomUUID());
        ScheduledJob j = jobs.claim("w").orElseThrow();
        assertThat(jobs.fail(j, "w", "boom")).isEqualTo(JobStatus.READY);
        ScheduledJob afterFirst = repo.findById(j.getId()).orElseThrow();
        assertThat(Duration.between(clock.instant(), afterFirst.getNextAttemptAt()).toSeconds()).isBetween(25L, 31L);
        assertThat(jobs.claim("w")).isEmpty(); // not due yet

        clock.advance(Duration.ofSeconds(31));
        j = jobs.claim("w").orElseThrow();
        assertThat(jobs.fail(j, "w", "boom")).isEqualTo(JobStatus.READY);
        assertThat(Duration.between(clock.instant(), repo.findById(j.getId()).orElseThrow().getNextAttemptAt()).toSeconds())
                .isBetween(115L, 121L); // 2 minutes
        clock.advance(Duration.ofMinutes(3));
        j = jobs.claim("w").orElseThrow();
        assertThat(jobs.fail(j, "w", "boom")).isEqualTo(JobStatus.DEAD); // max-attempts 3 in tests
        assertThat(repo.findById(j.getId()).orElseThrow().getStatus()).isEqualTo(JobStatus.DEAD);
        assertThat(jobs.requeue(j.getId())).isTrue();
    }
}
