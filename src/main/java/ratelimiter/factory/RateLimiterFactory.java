package ratelimiter.factory;

import ratelimiter.algorithms.FixedWindowRateLimiter;
import ratelimiter.algorithms.LeakyBucketRateLimiter;
import ratelimiter.algorithms.SlidingWindowCounterRateLimiter;
import ratelimiter.algorithms.SlidingWindowRateLimiter;
import ratelimiter.algorithms.TokenBucketRateLimiter;
import ratelimiter.core.RateLimitConfig;
import ratelimiter.core.RateLimiter;

/**
 * Factory Pattern — decouples callers from concrete algorithm classes.
 *
 * Callers request an algorithm by name (or enum); the factory handles
 * instantiation. Adding a new algorithm = one new case here + new class.
 * Nothing else changes.
 */
public final class RateLimiterFactory {

    public enum Algorithm {
        FIXED_WINDOW,
        SLIDING_WINDOW,
        SLIDING_WINDOW_COUNTER,
        TOKEN_BUCKET,
        LEAKY_BUCKET
    }

    private RateLimiterFactory() {}   // static factory, not instantiable

    public static RateLimiter create(Algorithm algorithm, RateLimitConfig config) {
        switch (algorithm) {
            case FIXED_WINDOW:   return new FixedWindowRateLimiter(config);
            case SLIDING_WINDOW: return new SlidingWindowRateLimiter(config);
            case SLIDING_WINDOW_COUNTER: return new SlidingWindowCounterRateLimiter(config);
            case TOKEN_BUCKET:     return new TokenBucketRateLimiter(config);
            case LEAKY_BUCKET:     return new LeakyBucketRateLimiter(config);
            default:
                throw new IllegalArgumentException("Algorithm not yet implemented: " + algorithm);
        }
    }
}
