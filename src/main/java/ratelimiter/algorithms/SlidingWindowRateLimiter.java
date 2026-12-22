package ratelimiter.algorithms;

import ratelimiter.core.RateLimitConfig;
import ratelimiter.core.RateLimitResult;

import java.util.ArrayDeque;
import java.util.function.LongSupplier;

/**
 * Sliding window log: remembers the timestamp of every accepted request.
 * Exact over any rolling window, at O(limit) memory per key.
 */
public final class SlidingWindowRateLimiter extends KeyedRateLimiter<ArrayDeque<Long>> {

    public SlidingWindowRateLimiter(RateLimitConfig config) {
        this(config, MonotonicClock.millis());
    }

    /** @param clock millisecond time source; tests pass a manual clock */
    public SlidingWindowRateLimiter(RateLimitConfig config, LongSupplier clock) {
        super(config, clock);
    }

    @Override ArrayDeque<Long> newState(long now) { return new ArrayDeque<>(); }

    @Override
    RateLimitResult acquire(ArrayDeque<Long> log, long now) {
        expire(log, now);
        if (log.size() < config.getMaxRequests()) {
            log.addLast(now);
            return RateLimitResult.allowed(config.getMaxRequests() - log.size());
        }
        return RateLimitResult.denied(log.peekFirst() + config.getWindowMillis() - now);
    }

    @Override
    long remaining(ArrayDeque<Long> log, long now) {
        expire(log, now);
        return config.getMaxRequests() - log.size();
    }

    private void expire(ArrayDeque<Long> log, long now) {
        while (!log.isEmpty() && log.peekFirst() <= now - config.getWindowMillis()) {
            log.pollFirst();
        }
    }

    @Override
    boolean isIdle(ArrayDeque<Long> state, long now) {
        expire(state, now);
        return state.isEmpty();
    }

    @Override public String algorithmName() { return "SlidingWindowLog"; }
}
