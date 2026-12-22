package ratelimiter;

import ratelimiter.algorithms.FixedWindowRateLimiter;
import ratelimiter.algorithms.LeakyBucketRateLimiter;
import ratelimiter.factory.RateLimiterFactory;
import ratelimiter.algorithms.SlidingWindowCounterRateLimiter;
import ratelimiter.algorithms.SlidingWindowRateLimiter;
import ratelimiter.algorithms.TokenBucketRateLimiter;
import ratelimiter.core.RateLimitConfig;
import ratelimiter.core.RateLimiter;

import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static ratelimiter.TestRunner.check;
import static ratelimiter.TestRunner.equal;
import static ratelimiter.TestRunner.test;

final class RateLimiterTests {

    static void run() {
        test("fixed window allows up to the limit", () -> {
            RateLimiter limiter = new FixedWindowRateLimiter(config(5, 60_000), new ManualClock());
            for (int i = 0; i < 5; i++) check(limiter.isAllowed("T1"), "request " + i);
            check(!limiter.isAllowed("T1"), "6th request must be denied");
        });

        test("keys are independent", () -> {
            RateLimiter limiter = new FixedWindowRateLimiter(config(1, 60_000), new ManualClock());
            check(limiter.isAllowed("T1"), "T1");
            check(!limiter.isAllowed("T1"), "T1 exhausted");
            check(limiter.isAllowed("T2"), "T2 unaffected");
        });

        test("fixed window resets exactly at the boundary", () -> {
            ManualClock clock = new ManualClock();
            RateLimiter limiter = new FixedWindowRateLimiter(config(1, 100), clock);
            check(limiter.isAllowed("T1"), "first");
            clock.advance(99);
            check(!limiter.isAllowed("T1"), "still inside window");
            clock.advance(1);
            check(limiter.isAllowed("T1"), "new window");
        });

        test("sliding window frees quota one request at a time", () -> {
            ManualClock clock = new ManualClock();
            RateLimiter limiter = new SlidingWindowRateLimiter(config(2, 200), clock);
            check(limiter.isAllowed("T1"), "t=0");
            clock.advance(100);
            check(limiter.isAllowed("T1"), "t=100");
            clock.advance(99);
            check(!limiter.isAllowed("T1"), "t=199 full");
            clock.advance(1);
            check(limiter.isAllowed("T1"), "t=200 first entry expired");
            check(!limiter.isAllowed("T1"), "second entry still counted");
        });

        test("remaining quota is reported", () -> {
            RateLimiter limiter = new SlidingWindowRateLimiter(config(5, 60_000), new ManualClock());
            equal(5L, limiter.remainingQuota("T1"));
            limiter.isAllowed("T1");
            equal(4L, limiter.remainingQuota("T1"));
        });

        test("denial says how long to wait", () -> {
            ManualClock clock = new ManualClock();
            for (RateLimiter limiter : new RateLimiter[] {
                    new FixedWindowRateLimiter(config(1, 1_000), clock),
                    new SlidingWindowRateLimiter(config(1, 1_000), clock)}) {
                equal(0L, limiter.tryAcquire("k").getRemainingQuota());
                clock.advance(400);
                equal(600L, limiter.tryAcquire("k").getRetryAfterMillis());
                clock.advance(600);
                check(limiter.isAllowed("k"), limiter.algorithmName() + " after retryAfter");
            }
        });

        test("token bucket allows a burst then refills steadily", () -> {
            ManualClock clock = new ManualClock();
            RateLimiter limiter = new TokenBucketRateLimiter(config(10, 1_000), clock);
            for (int i = 0; i < 10; i++) check(limiter.isAllowed("k"), "burst " + i);
            equal(100L, limiter.tryAcquire("k").getRetryAfterMillis());
            clock.advance(100);
            check(limiter.isAllowed("k"), "one token refilled");
            check(!limiter.isAllowed("k"), "only one");
            clock.advance(60_000);
            equal(10L, limiter.remainingQuota("k"));
        });

        test("concurrent callers never exceed the token bucket capacity",
             () -> hammer(new TokenBucketRateLimiter(config(100, 60_000), new ManualClock())));
        test("sliding window counter weighs the previous window", () -> {
            ManualClock clock = new ManualClock();   // starts on a window boundary
            RateLimiter limiter = new SlidingWindowCounterRateLimiter(config(10, 1_000), clock);
            for (int i = 0; i < 10; i++) check(limiter.isAllowed("k"), "fill " + i);
            clock.advance(1_000);
            check(!limiter.isAllowed("k"), "no burst at the boundary");
            clock.advance(500);                      // half of the previous window remains
            equal(5L, limiter.remainingQuota("k"));
        });

        test("sliding window counter retry-after is sufficient", () -> {
            ManualClock clock = new ManualClock();
            RateLimiter limiter = new SlidingWindowCounterRateLimiter(config(7, 1_000), clock);
            for (int step = 0; step < 500; step++) {
                var result = limiter.tryAcquire("k");
                if (!result.isAllowed()) {
                    clock.advance(result.getRetryAfterMillis());
                    check(limiter.isAllowed("k"), "denied again at step " + step);
                }
                clock.advance(step % 37);
            }
        });

        test("leaky bucket drains one slot per interval", () -> {
            ManualClock clock = new ManualClock();
            RateLimiter limiter = new LeakyBucketRateLimiter(config(4, 1_000), clock);
            for (int i = 0; i < 4; i++) check(limiter.isAllowed("k"), "fill " + i);
            equal(250L, limiter.tryAcquire("k").getRetryAfterMillis());
            clock.advance(250);
            check(limiter.isAllowed("k"), "one slot drained");
            check(!limiter.isAllowed("k"), "only one");
        });

        test("factory builds every advertised algorithm", () -> {
            for (var algorithm : RateLimiterFactory.Algorithm.values()) {
                check(RateLimiterFactory.create(algorithm, config(3, 1_000)).isAllowed("k"), algorithm.name());
            }
        });

        test("idle keys are evicted and active keys kept", () -> {
            ManualClock clock = new ManualClock();
            for (var limiter : new ratelimiter.algorithms.TokenBucketRateLimiter[] {
                    new TokenBucketRateLimiter(config(2, 1_000), clock)}) {
                limiter.isAllowed("old");
                clock.advance(5_000);
                limiter.isAllowed("new");
                equal(1, limiter.evictIdle());
                equal(1, limiter.trackedKeys());
            }
            var log = new SlidingWindowRateLimiter(config(1, 100), clock);
            log.isAllowed("k");
            equal(0, log.evictIdle());
            clock.advance(100);
            equal(1, log.evictIdle());
        });

        test("cached enrichment consumes no quota", () -> {
            var registry = new ratelimiter.registry.RateLimiterRegistry();
            var limiter = new FixedWindowRateLimiter(config(2, 60_000), new ManualClock());
            registry.register("openai", limiter);
            var service = new ratelimiter.service.DataEnrichmentService(
                    new ratelimiter.gateway.ExternalResourceGateway(registry, request -> "done " + request));
            service.enrich("T1", "plain");
            service.enrich("T1", "ENRICH:a");
            service.enrich("T1", "ENRICH:a");
            equal(1L, limiter.remainingQuota("openai:T1"));
        });

        test("concurrent callers never exceed the fixed window limit",
             () -> hammer(new FixedWindowRateLimiter(config(100, 60_000))));
        test("concurrent callers never exceed the sliding window limit",
             () -> hammer(new SlidingWindowRateLimiter(config(100, 60_000))));
    }

    static RateLimitConfig config(long max, long windowMillis) {
        return RateLimitConfig.of(max, Duration.ofMillis(windowMillis));
    }

    static void hammer(RateLimiter limiter) throws InterruptedException {
        AtomicInteger allowed = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(16);
        for (int i = 0; i < 2_000; i++) {
            pool.submit(() -> { if (limiter.isAllowed("shared")) allowed.incrementAndGet(); });
        }
        pool.shutdown();
        check(pool.awaitTermination(10, TimeUnit.SECONDS), "pool did not finish");
        equal(100, allowed.get());
    }
}
