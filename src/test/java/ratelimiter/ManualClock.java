package ratelimiter;

import java.util.function.LongSupplier;

/** Clock advanced by hand so time-based tests are exact and never sleep. */
final class ManualClock implements LongSupplier {
    private long now = 1_000_000;

    void advance(long millis) { now += millis; }

    @Override public long getAsLong() { return now; }
}
