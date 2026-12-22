package ratelimiter.algorithms;

import ratelimiter.core.RateLimitConfig;
import ratelimiter.core.RateLimitResult;

import java.util.function.LongSupplier;

/**
 * Leaky bucket as a meter, implemented with GCRA (Generic Cell Rate Algorithm).
 * Stores only the "theoretical arrival time" of the next request per key.
 * Each accepted request pushes it forward by {@code window / limit}; a request is
 * refused when that would run more than one window ahead of the clock.
 */
public final class LeakyBucketRateLimiter extends KeyedRateLimiter<LeakyBucketRateLimiter.Meter> {

    private static final double EPSILON = 1e-6;

    static final class Meter {
        double theoreticalArrival;

        Meter(double start) { theoreticalArrival = start; }
    }

    private final double interval;

    public LeakyBucketRateLimiter(RateLimitConfig config) {
        this(config, MonotonicClock.millis());
    }

    public LeakyBucketRateLimiter(RateLimitConfig config, LongSupplier clock) {
        super(config, clock);
        this.interval = (double) config.getWindowMillis() / config.getMaxRequests();
    }

    @Override Meter newState(long now) { return new Meter(now); }

    @Override
    RateLimitResult acquire(Meter meter, long now) {
        double next = Math.max(meter.theoreticalArrival, now) + interval;
        double excess = next - now - config.getWindowMillis();
        if (excess > EPSILON) {
            return RateLimitResult.denied((long) Math.ceil(excess - EPSILON));
        }
        meter.theoreticalArrival = next;
        return RateLimitResult.allowed(remaining(meter, now));
    }

    @Override
    long remaining(Meter meter, long now) {
        double backlog = Math.max(0, meter.theoreticalArrival - now);
        return (long) ((config.getWindowMillis() - backlog + EPSILON) / interval);
    }

    @Override
    boolean isIdle(Meter state, long now) {
        return state.theoreticalArrival <= now;
    }

    @Override public String algorithmName() { return "LeakyBucket(GCRA)"; }
}
