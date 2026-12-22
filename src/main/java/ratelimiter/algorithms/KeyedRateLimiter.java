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

    abstract S newState(long now);

    /** Decides one request and updates {@code state}. */
    abstract RateLimitResult acquire(S state, long now);

    abstract long remaining(S state, long now);
}
