package com.paysplit.scheduler.service;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("paysplit.worker")
public record WorkerProperties(boolean enabled, long pollIntervalMs, Duration lease, int maxAttempts,
                               List<Duration> backoff) {

    /** Delay before the next try after `attemptsSoFar` failed attempts (1-based). */
    public Duration backoffAfter(int attemptsSoFar) {
        if (backoff == null || backoff.isEmpty()) {
            return Duration.ofSeconds(30);
        }
        return backoff.get(Math.min(Math.max(attemptsSoFar, 1), backoff.size()) - 1);
    }
}
