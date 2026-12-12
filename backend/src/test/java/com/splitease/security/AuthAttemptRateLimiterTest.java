package com.splitease.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class AuthAttemptRateLimiterTest {

    @Test
    void expiresAttemptsAfterFifteenMinutes() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-12T12:00:00Z"));
        AuthAttemptRateLimiter limiter = new AuthAttemptRateLimiter(clock);
        addFiveFailures(limiter, "192.0.2.1", "person@example.com");

        assertThat(limiter.retryAfterSeconds("192.0.2.1", "person@example.com")).isEqualTo(900);

        clock.advance(Duration.ofMinutes(15));

        assertThat(limiter.retryAfterSeconds("192.0.2.1", "person@example.com")).isZero();
    }

    @Test
    void successfulAuthenticationResetsFailures() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-12T12:00:00Z"));
        AuthAttemptRateLimiter limiter = new AuthAttemptRateLimiter(clock);
        addFiveFailures(limiter, "192.0.2.1", "person@example.com");

        limiter.recordSuccess("192.0.2.1", "person@example.com");

        assertThat(limiter.retryAfterSeconds("192.0.2.1", "person@example.com")).isZero();
    }

    @Test
    void failuresFromDifferentIpsAreIndependent() {
        AuthAttemptRateLimiter limiter = new AuthAttemptRateLimiter(
                new MutableClock(Instant.parse("2026-12-12T12:00:00Z")));
        addFiveFailures(limiter, "192.0.2.1", "person@example.com");

        assertThat(limiter.retryAfterSeconds("192.0.2.2", "person@example.com")).isZero();
        assertThat(limiter.retryAfterSeconds("192.0.2.1", "person@example.com")).isEqualTo(900);
    }

    @Test
    void failuresForDifferentEmailsAreIndependent() {
        AuthAttemptRateLimiter limiter = new AuthAttemptRateLimiter(
                new MutableClock(Instant.parse("2026-12-12T12:00:00Z")));
        addFiveFailures(limiter, "192.0.2.1", "first@example.com");

        assertThat(limiter.retryAfterSeconds("192.0.2.1", "second@example.com")).isZero();
    }

    @Test
    void refreshFailuresAreLimitedToThirtyPerMinutePerIp() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-12T12:00:00Z"));
        AuthAttemptRateLimiter limiter = new AuthAttemptRateLimiter(clock);
        for (int attempt = 0; attempt < 30; attempt++) {
            limiter.recordRefreshFailure("192.0.2.9");
        }

        assertThat(limiter.retryAfterSecondsForRefresh("192.0.2.9")).isEqualTo(60);
        assertThat(limiter.retryAfterSecondsForRefresh("192.0.2.10")).isZero();

        clock.advance(Duration.ofMinutes(1));

        assertThat(limiter.retryAfterSecondsForRefresh("192.0.2.9")).isZero();
    }

    private void addFiveFailures(AuthAttemptRateLimiter limiter, String ipAddress, String email) {
        for (int attempt = 0; attempt < 5; attempt++) {
            limiter.recordFailure(ipAddress, email);
        }
    }

    private static final class MutableClock extends Clock {
        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new MutableClock(instant);
        }

        @Override
        public Instant instant() {
            return instant;
        }

        private void advance(Duration duration) {
            instant = instant.plus(duration);
        }
    }
}
