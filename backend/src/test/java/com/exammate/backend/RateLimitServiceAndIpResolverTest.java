package com.exammate.backend;

import com.exammate.backend.security.ClientIpResolver;
import com.exammate.backend.service.RateLimitService;
import com.exammate.backend.service.RateLimitService.RateLimitDecision;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class RateLimitServiceAndIpResolverTest {

    @Test
    void slidingWindowEnforcesLimitAndResetsAfterWindow() {
        MutableClock clock = new MutableClock(1_700_000_000_000L);
        RateLimitService service = new RateLimitService(clock);

        RateLimitDecision first = service.tryConsume("login:1.2.3.4", 2, 10);
        assertTrue(first.allowed());
        assertEquals(1, first.remaining());

        clock.advanceMillis(2_000);
        RateLimitDecision second = service.tryConsume("login:1.2.3.4", 2, 10);
        assertTrue(second.allowed());
        assertEquals(0, second.remaining());

        RateLimitDecision third = service.tryConsume("login:1.2.3.4", 2, 10);
        assertFalse(third.allowed());
        assertEquals(0, third.remaining());
        assertTrue(third.retryAfterSeconds() >= 1);

        // Advance past the first request's 10s window -> 1 slot frees up
        clock.advanceMillis(8_001);
        RateLimitDecision afterWindow = service.tryConsume("login:1.2.3.4", 2, 10);
        assertTrue(afterWindow.allowed());
    }

    @Test
    void concurrentRequestsRespectExactLimitThreadSafely() throws Exception {
        RateLimitService service = new RateLimitService();
        int threads = 20;
        int limit = 7;

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Callable<Boolean>> tasks = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            tasks.add(() -> {
                ready.countDown();
                start.await();
                return service.tryConsume("concurrent:key", limit, 60).allowed();
            });
        }

        List<Future<Boolean>> futures = new ArrayList<>();
        for (Callable<Boolean> task : tasks) {
            futures.add(pool.submit(task));
        }
        ready.await();
        start.countDown();

        int allowedCount = 0;
        for (Future<Boolean> future : futures) {
            if (future.get()) {
                allowedCount++;
            }
        }
        pool.shutdown();

        assertEquals(limit, allowedCount);
    }

    @Test
    void clientIpResolverIgnoresSpoofedForwardedHeadersUnlessFromTrustedProxy() {
        ClientIpResolver noTrustedProxies = new ClientIpResolver(List.of());
        MockHttpServletRequest spoofedDirect = new MockHttpServletRequest();
        spoofedDirect.setRemoteAddr("198.51.100.25");
        spoofedDirect.addHeader("X-Forwarded-For", "203.0.113.9");
        assertEquals("198.51.100.25", noTrustedProxies.resolveClientIp(spoofedDirect));

        ClientIpResolver cidrTrusted = new ClientIpResolver(List.of("10.0.0.0/8", "127.0.0.1"));
        // Untrusted peer still cannot spoof X-Forwarded-For
        assertEquals("198.51.100.25", cidrTrusted.resolveClientIp(spoofedDirect));

        // Trusted proxy chain: left-most spoofed IP ignored, right-most untrusted IP chosen
        MockHttpServletRequest proxied = new MockHttpServletRequest();
        proxied.setRemoteAddr("10.0.5.12");
        proxied.addHeader("X-Forwarded-For", "9.9.9.9, 203.0.113.77, 10.0.2.4");
        assertEquals("203.0.113.77", cidrTrusted.resolveClientIp(proxied));
    }

    private static final class MutableClock extends Clock {
        private final AtomicLong millis;

        MutableClock(long initialMillis) {
            this.millis = new AtomicLong(initialMillis);
        }

        void advanceMillis(long delta) {
            millis.addAndGet(delta);
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(millis.get());
        }
    }
}
