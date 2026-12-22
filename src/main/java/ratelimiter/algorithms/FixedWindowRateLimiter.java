package ratelimiter.algorithms;

import ratelimiter.core.RateLimitConfig;
import ratelimiter.core.RateLimitResult;

import java.util.function.LongSupplier;

/**
 * Fixed window counter: one counter per key, reset every window.
 * O(1) time and memory, but allows up to twice the limit around a window edge.
 */
public final class FixedWindowRateLimiter extends KeyedRateLimiter<FixedWindowRateLimiter.Window> {

    static final class Window {
        long start;
        long count;

        Window(long start) { this.start = start; }
    }

    public FixedWindowRateLimiter(RateLimitConfig config) {
        this(config, MonotonicClock.millis());
    }

    /** @param clock millisecond time source; tests pass a manual clock */
    public FixedWindowRateLimiter(RateLimitConfig config, LongSupplier clock) {
        super(config, clock);
    }

    @Override Window newState(long now) { return new Window(now); }

    @Override
    RateLimitResult acquire(Window window, long now) {
        roll(window, now);
        if (window.count < config.getMaxRequests()) {
            window.count++;
            return RateLimitResult.allowed(config.getMaxRequests() - window.count);
        }
        return RateLimitResult.denied(window.start + config.getWindowMillis() - now);
    }

    @Override
    long remaining(Window window, long now) {
        roll(window, now);
        return config.getMaxRequests() - window.count;
    }

    private void roll(Window window, long now) {
        if (now - window.start >= config.getWindowMillis()) {
            window.start = now;
            window.count = 0;
        }
    }

    @Override
    boolean isIdle(Window state, long now) {
        return now - state.start >= config.getWindowMillis();
    }

    @Override public String algorithmName() { return "FixedWindowCounter"; }
}
