package ratelimiter.algorithms;

import ratelimiter.core.RateLimitConfig;
import ratelimiter.core.RateLimitResult;

import java.util.function.LongSupplier;

/**
 * Token bucket: holds up to {@code maxRequests} tokens and refills continuously at
 * {@code maxRequests / window}. Permits bursts after quiet periods while bounding
 * the long-run rate, in O(1) memory per key.
 */
public final class TokenBucketRateLimiter extends KeyedRateLimiter<TokenBucketRateLimiter.Bucket> {

    static final class Bucket {
        double tokens;
        long refilledAt;

        Bucket(double tokens, long refilledAt) {
            this.tokens = tokens;
            this.refilledAt = refilledAt;
        }
    }

    private final double tokensPerMilli;

    public TokenBucketRateLimiter(RateLimitConfig config) {
        this(config, MonotonicClock.millis());
    }

    public TokenBucketRateLimiter(RateLimitConfig config, LongSupplier clock) {
        super(config, clock);
        this.tokensPerMilli = (double) config.getMaxRequests() / config.getWindowMillis();
    }

    @Override Bucket newState(long now) { return new Bucket(config.getMaxRequests(), now); }

    @Override
    RateLimitResult acquire(Bucket bucket, long now) {
        refill(bucket, now);
        if (bucket.tokens >= 1) {
            bucket.tokens -= 1;
            return RateLimitResult.allowed((long) bucket.tokens);
        }
        return RateLimitResult.denied((long) Math.ceil((1 - bucket.tokens) / tokensPerMilli));
    }

    @Override
    long remaining(Bucket bucket, long now) {
        refill(bucket, now);
        return (long) bucket.tokens;
    }

    private void refill(Bucket bucket, long now) {
        bucket.tokens = Math.min(config.getMaxRequests(),
                bucket.tokens + (now - bucket.refilledAt) * tokensPerMilli);
        bucket.refilledAt = now;
    }

    @Override
    boolean isIdle(Bucket state, long now) {
        refill(state, now);
        return state.tokens >= config.getMaxRequests();
    }

    @Override public String algorithmName() { return "TokenBucket"; }
}
