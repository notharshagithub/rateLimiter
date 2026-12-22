package ratelimiter.core;

/**
 * Core abstraction for all rate limiting algorithms.
 *
 * Strategy Pattern: each algorithm implements this interface.
 * Internal services call isAllowed() before making any external resource call.
 * The caller never knows which algorithm is running underneath.
 */
public interface RateLimiter {

    /**
     * Atomically decides whether one request for {@code key} may proceed and
     * consumes quota if so.
     *
     * @param key tenant ID, API key, customer ID, etc.
     * @return decision with remaining quota, or how long to wait before retrying
     */
    RateLimitResult tryAcquire(String key);

    /** Convenience for callers that only need the decision. */
    default boolean isAllowed(String key) {
        return tryAcquire(key).isAllowed();
    }

    /**
     * Returns remaining quota for the key in the current window.
     * Useful for adding X-RateLimit-Remaining headers or dashboards.
     */
    long remainingQuota(String key);

    /**
     * Returns the algorithm name — used for logging/monitoring.
     */
    String algorithmName();
}
