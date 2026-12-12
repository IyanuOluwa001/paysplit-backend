package com.paysplit.auth.service;

import com.paysplit.common.TooManyRequestsException;
import com.paysplit.config.SecurityProperties;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Small fixed-capacity token bucket per key (client IP + action), refilled continuously.
 * In memory, so the limit is per application instance; fine for one free-tier instance,
 * a shared store would be needed with several instances.
 */
@Component
public class RateLimiter {
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final Clock clock;
    private final int perMinute;

    public RateLimiter(Clock clock, SecurityProperties props) {
        this.clock = clock;
        this.perMinute = props.authRateLimitPerMinute() <= 0 ? 10 : props.authRateLimitPerMinute();
    }

    public void check(String key) {
        if (buckets.size() > 50_000) {
            buckets.clear(); // crude memory guard against key flooding
        }
        Bucket b = buckets.computeIfAbsent(key, k -> new Bucket(perMinute, clock.millis()));
        if (!b.tryTake(clock.millis(), perMinute)) {
            throw new TooManyRequestsException();
        }
    }

    public void reset() {
        buckets.clear();
    }

    private static final class Bucket {
        private double tokens;
        private long last;

        Bucket(int capacity, long now) {
            this.tokens = capacity;
            this.last = now;
        }

        synchronized boolean tryTake(long now, int capacity) {
            tokens = Math.min(capacity, tokens + (now - last) * capacity / 60_000.0);
            last = now;
            if (tokens >= 1) {
                tokens -= 1;
                return true;
            }
            return false;
        }
    }
}
