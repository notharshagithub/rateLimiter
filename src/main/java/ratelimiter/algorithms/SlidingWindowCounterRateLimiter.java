package ratelimiter.algorithms;

import ratelimiter.core.RateLimitConfig;
import ratelimiter.core.RateLimitResult;

import java.util.function.LongSupplier;

/**
 * Sliding window counter: estimates the rolling count as
 * {@code current + previous * (fraction of the previous window still in range)}.
 * Approximates the sliding log in O(1) memory per key; the estimate assumes the
 * previous window's requests were evenly spread.
 */
public final class SlidingWindowCounterRateLimiter
        extends KeyedRateLimiter<SlidingWindowCounterRateLimiter.Counters> {

    static final class Counters {
        long index;
        long current;
        long previous;
    }

    public SlidingWindowCounterRateLimiter(RateLimitConfig config) {
        this(config, MonotonicClock.millis());
    }

    public SlidingWindowCounterRateLimiter(RateLimitConfig config, LongSupplier clock) {
        super(config, clock);
    }

    @Override
    Counters newState(long now) {
        Counters counters = new Counters();
        counters.index = Math.floorDiv(now, config.getWindowMillis());
        return counters;
    }

    @Override
    RateLimitResult acquire(Counters c, long now) {
        double used = estimate(c, now);
        long max = config.getMaxRequests();
        if (used + 1 <= max) {
            c.current++;
            return RateLimitResult.allowed((long) (max - used - 1));
        }
        return RateLimitResult.denied(retryAfter(c, now));
    }

    @Override
    long remaining(Counters c, long now) {
        return Math.max(0, (long) (config.getMaxRequests() - estimate(c, now)));
    }

    private double estimate(Counters c, long now) {
        long window = config.getWindowMillis();
        long index = Math.floorDiv(now, window);
        if (index != c.index) {
            c.previous = index == c.index + 1 ? c.current : 0;
            c.current = 0;
            c.index = index;
        }
        double overlap = 1.0 - (double) Math.floorMod(now, window) / window;
        return c.current + c.previous * overlap;
    }

    /** Milliseconds until the weighted estimate leaves room for one request. */
    private long retryAfter(Counters c, long now) {
        long window = config.getWindowMillis();
        long elapsed = Math.floorMod(now, window);
        long spare = config.getMaxRequests() - 1 - c.current;
        if (spare >= 0 && c.previous > 0) {
            // previous * (1 - t / window) <= spare
            long t = (long) Math.ceil(window * (1.0 - (double) spare / c.previous));
            return Math.max(1, t - elapsed);
        }
        // The current window is full: wait for it to become "previous" and decay.
        double fraction = 1.0 - (double) (config.getMaxRequests() - 1) / c.current;
        return window - elapsed + (long) Math.ceil(window * Math.max(0, fraction));
    }

    @Override
    boolean isIdle(Counters state, long now) {
        estimate(state, now);
        return state.current == 0 && state.previous == 0;
    }

    @Override public String algorithmName() { return "SlidingWindowCounter"; }
}
