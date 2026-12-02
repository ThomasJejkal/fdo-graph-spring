package edu.kit.datamanager.fdograph.core.query;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

class CachedTest {

    private final AtomicInteger computed = new AtomicInteger();
    private final AtomicLong now = new AtomicLong();

    private Cached<Integer> cached(Duration ttl) {
        return new Cached<>(ttl, computed::incrementAndGet, now::get);
    }

    @Test
    void theValueIsReusedUntilItIsOld() {
        var cached = cached(Duration.ofMinutes(5));

        assertThat(cached.get()).isEqualTo(1);
        now.set(Duration.ofMinutes(4).toNanos());
        assertThat(cached.get()).isEqualTo(1);
        now.set(Duration.ofMinutes(5).toNanos());
        assertThat(cached.get()).isEqualTo(2);
        assertThat(computed).hasValue(2);
    }

    @Test
    void aTtlOfZeroComputesEveryTime() {
        var cached = cached(Duration.ZERO);

        assertThat(cached.get()).isEqualTo(1);
        assertThat(cached.get()).isEqualTo(2);
    }

    @Test
    void aTtlStartsWhenTheValueIsComputedNotWhenItIsCreated() {
        now.set(Duration.ofHours(1).toNanos());
        var cached = cached(Duration.ofMinutes(5));

        assertThat(cached.get()).isEqualTo(1);
        assertThat(cached.get()).isEqualTo(1);
    }
}
