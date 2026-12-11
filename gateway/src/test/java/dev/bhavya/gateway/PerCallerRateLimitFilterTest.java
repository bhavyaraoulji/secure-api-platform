package dev.bhavya.gateway;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class PerCallerRateLimitFilterTest {

    /** A clock the test can move forward. */
    static class TestClock extends Clock {
        final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-01-01T00:00:00Z"));
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now.get(); }
        void advance(Duration d) { now.set(now.get().plus(d)); }
    }

    @Test
    void allowsUpToTheLimitThenBlocks() {
        PerCallerRateLimitFilter filter = new PerCallerRateLimitFilter(3, 60, new TestClock());
        assertThat(filter.tryAcquire("alice")).isTrue();
        assertThat(filter.tryAcquire("alice")).isTrue();
        assertThat(filter.tryAcquire("alice")).isTrue();
        assertThat(filter.tryAcquire("alice")).isFalse();
    }

    @Test
    void eachCallerHasTheirOwnLimit() {
        PerCallerRateLimitFilter filter = new PerCallerRateLimitFilter(1, 60, new TestClock());
        assertThat(filter.tryAcquire("alice")).isTrue();
        assertThat(filter.tryAcquire("alice")).isFalse();
        assertThat(filter.tryAcquire("bob")).isTrue();
    }

    @Test
    void limitResetsAfterTheWindow() {
        TestClock clock = new TestClock();
        PerCallerRateLimitFilter filter = new PerCallerRateLimitFilter(1, 60, clock);
        assertThat(filter.tryAcquire("alice")).isTrue();
        assertThat(filter.tryAcquire("alice")).isFalse();
        clock.advance(Duration.ofSeconds(61));
        assertThat(filter.tryAcquire("alice")).isTrue();
    }
}
