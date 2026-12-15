package com.exammate.backend.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Thread-safe, in-memory sliding-window rate limiter.
 *
 * <p>Single-instance only: counters live in local JVM memory and are not shared across
 * horizontally scaled instances.</p>
 */
@Service
public class RateLimitService {

    private static final int MAX_BUCKETS = 20_000;
    private static final int CLEANUP_INTERVAL = 256;

    private final Clock clock;
    private final ConcurrentHashMap<String, SlidingWindowBucket> buckets = new ConcurrentHashMap<>();
    private final AtomicInteger checkCounter = new AtomicInteger(0);

    @Autowired
    public RateLimitService() {
        this(Clock.systemUTC());
    }

    public RateLimitService(Clock clock) {
        this.clock = clock;
    }

    public RateLimitDecision tryConsume(String key, int maxRequests, int windowSeconds) {
        int safeLimit = Math.max(1, maxRequests);
        long windowMillis = Math.max(1L, windowSeconds) * 1000L;
        long nowMillis = clock.millis();

        if (checkCounter.incrementAndGet() % CLEANUP_INTERVAL == 0 || buckets.size() > MAX_BUCKETS) {
            evictExpired(nowMillis);
        }

        if (buckets.size() >= MAX_BUCKETS && !buckets.containsKey(key)) {
            // Bounded memory protection under high-cardinality IP floods without blocking existing keys
            evictOldestIfNeeded();
        }

        SlidingWindowBucket bucket = buckets.computeIfAbsent(key, ignored -> new SlidingWindowBucket());
        return bucket.tryConsume(nowMillis, safeLimit, windowMillis);
    }

    public void clear() {
        buckets.clear();
    }

    private void evictExpired(long nowMillis) {
        buckets.entrySet().removeIf(entry -> entry.getValue().isIdleExpired(nowMillis));
    }

    private void evictOldestIfNeeded() {
        int toRemove = Math.max(1, MAX_BUCKETS / 10);
        var iterator = buckets.keySet().iterator();
        while (iterator.hasNext() && toRemove > 0) {
            iterator.next();
            iterator.remove();
            toRemove--;
        }
    }

    public record RateLimitDecision(
            boolean allowed,
            int limit,
            int remaining,
            long retryAfterSeconds,
            long resetEpochSeconds
    ) {
    }

    private static final class SlidingWindowBucket {
        private final Deque<Long> timestamps = new ArrayDeque<>();
        private volatile long expiresAtMillis = 0L;

        synchronized RateLimitDecision tryConsume(long nowMillis, int maxRequests, long windowMillis) {
            long cutoff = nowMillis - windowMillis;
            while (!timestamps.isEmpty() && timestamps.peekFirst() <= cutoff) {
                timestamps.pollFirst();
            }

            if (timestamps.size() < maxRequests) {
                timestamps.addLast(nowMillis);
                expiresAtMillis = nowMillis + windowMillis;
                int remaining = maxRequests - timestamps.size();
                long oldest = timestamps.peekFirst() != null ? timestamps.peekFirst() : nowMillis;
                long resetEpochSeconds = (oldest + windowMillis + 999L) / 1000L;
                return new RateLimitDecision(true, maxRequests, remaining, 0L, resetEpochSeconds);
            }

            long oldest = timestamps.peekFirst() != null ? timestamps.peekFirst() : nowMillis;
            long waitMillis = Math.max(1000L, (oldest + windowMillis) - nowMillis);
            long retryAfterSeconds = (waitMillis + 999L) / 1000L;
            long resetEpochSeconds = (oldest + windowMillis + 999L) / 1000L;
            expiresAtMillis = Math.max(expiresAtMillis, oldest + windowMillis);
            return new RateLimitDecision(false, maxRequests, 0, retryAfterSeconds, resetEpochSeconds);
        }

        boolean isIdleExpired(long nowMillis) {
            return expiresAtMillis > 0L && nowMillis >= expiresAtMillis;
        }
    }
}
