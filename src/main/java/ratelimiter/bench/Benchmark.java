package ratelimiter.bench;

import ratelimiter.core.RateLimitConfig;
import ratelimiter.core.RateLimiter;
import ratelimiter.factory.RateLimiterFactory;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Rough in-process throughput comparison (not JMH): use it to compare algorithms
 * on one machine, not as an absolute figure.
 */
public final class Benchmark {

    private static final int THREADS = 8;
    private static final int OPS_PER_THREAD = 500_000;
    private static final int KEYS = 1_000;

    private Benchmark() {}

    public static void main(String[] args) throws InterruptedException {
        System.out.printf("%d threads, %d keys, %,d calls per run%n", THREADS, KEYS, THREADS * OPS_PER_THREAD);
        for (var algorithm : RateLimiterFactory.Algorithm.values()) {
            var config = RateLimitConfig.of(100, Duration.ofSeconds(1));
            run(RateLimiterFactory.create(algorithm, config));                    // warm-up
            double seconds = run(RateLimiterFactory.create(algorithm, config));
            System.out.printf("%-24s %6.1f M decisions/s%n", algorithm, THREADS * OPS_PER_THREAD / seconds / 1e6);
        }
    }

    private static double run(RateLimiter limiter) throws InterruptedException {
        String[] keys = new String[KEYS];
        for (int i = 0; i < KEYS; i++) keys[i] = "key-" + i;
        CountDownLatch start = new CountDownLatch(1);
        Thread[] threads = new Thread[THREADS];
        for (int t = 0; t < THREADS; t++) {
            threads[t] = new Thread(() -> {
                try {
                    start.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
                var random = ThreadLocalRandom.current();
                for (int i = 0; i < OPS_PER_THREAD; i++) limiter.tryAcquire(keys[random.nextInt(KEYS)]);
            });
            threads[t].start();
        }
        long begin = System.nanoTime();
        start.countDown();
        for (Thread thread : threads) thread.join();
        return (System.nanoTime() - begin) / 1e9;
    }
}
