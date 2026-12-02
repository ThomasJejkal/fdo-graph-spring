package edu.kit.datamanager.fdograph.core.query;

import java.time.Duration;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * A value that is expensive to compute and may be a few minutes old. Callers arriving while it is computed wait for
 * that one computation instead of each starting their own.
 */
final class Cached<T> {

    private final Duration ttl;
    private final Supplier<T> compute;
    private final LongSupplier nanos;
    private T value;
    private long computedAt;

    Cached(Duration ttl, Supplier<T> compute) {
        this(ttl, compute, System::nanoTime);
    }

    Cached(Duration ttl, Supplier<T> compute, LongSupplier nanos) {
        this.ttl = ttl;
        this.compute = compute;
        this.nanos = nanos;
    }

    synchronized T get() {
        long now = nanos.getAsLong();
        if (value == null || now - computedAt >= ttl.toNanos()) {
            value = compute.get();
            computedAt = now;
        }
        return value;
    }
}
