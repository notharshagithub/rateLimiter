package ratelimiter.algorithms;

import ratelimiter.core.RateLimitConfig;
import ratelimiter.core.RateLimitResult;
import ratelimiter.core.RateLimiter;

import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Shared per-key bookkeeping. Every read or write of a key's state happens inside
 * {@link ConcurrentHashMap#compute}, which makes each decision atomic per key
 * without a global lock.
 */
abstract class KeyedRateLimiter<S> implements RateLimiter {

    protected final RateLimitConfig config;
    private final LongSupplier clock;
    private final ConcurrentHashMap<String, S> states = new ConcurrentHashMap<>();

    KeyedRateLimiter(RateLimitConfig config, LongSupplier clock) {
        this.config = Objects.requireNonNull(config);
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    public final RateLimitResult tryAcquire(String key) {
        RateLimitResult[] result = new RateLimitResult[1];
        states.compute(key, (k, state) -> {
            long now = clock.getAsLong();
            S current = state == null ? newState(now) : state;
            result[0] = acquire(current, now);
            return current;
        });
        return result[0];
    }

    @Override
    public final long remainingQuota(String key) {
        long[] remaining = {config.getMaxRequests()};
        states.computeIfPresent(key, (k, state) -> {
            remaining[0] = remaining(state, clock.getAsLong());
            return state;
        });
        return remaining[0];
    }

    /**
     * Drops keys whose state is indistinguishable from a brand new one, so memory
     * does not grow with every key ever seen. Safe to call while serving traffic.
     *
     * @return number of keys removed
     */
    public final int evictIdle() {
        int removed = 0;
        for (String key : states.keySet()) {
            boolean[] idle = new boolean[1];
            states.computeIfPresent(key, (k, state) -> {
                idle[0] = isIdle(state, clock.getAsLong());
                return idle[0] ? null : state;
            });
            if (idle[0]) removed++;
        }
        return removed;
    }

    public final int trackedKeys() { return states.size(); }

    abstract boolean isIdle(S state, long now);

    abstract S newState(long now);

    /** Decides one request and updates {@code state}. */
    abstract RateLimitResult acquire(S state, long now);

    abstract long remaining(S state, long now);
}
