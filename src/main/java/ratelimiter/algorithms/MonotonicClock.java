package ratelimiter.algorithms;

import java.util.function.LongSupplier;

/** Millisecond clock that never jumps backwards when the system time is adjusted. */
final class MonotonicClock {
    private MonotonicClock() {}

    static LongSupplier millis() {
        return () -> System.nanoTime() / 1_000_000;
    }
}
