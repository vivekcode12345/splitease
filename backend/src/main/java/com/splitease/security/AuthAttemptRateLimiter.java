package com.splitease.security;

import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class AuthAttemptRateLimiter {

    private static final int MAX_FAILURES = 5;
    private static final Duration WINDOW = Duration.ofMinutes(15);
    static final int MAX_REFRESH_FAILURES = 30;
    private static final Duration REFRESH_WINDOW = Duration.ofMinutes(1);

    private final Clock clock;
    private final Map<AttemptKey, ArrayDeque<Instant>> failures = new HashMap<>();
    private final Map<String, ArrayDeque<Instant>> refreshFailures = new HashMap<>();

    public AuthAttemptRateLimiter(Clock clock) {
        this.clock = clock;
    }

    public synchronized long retryAfterSeconds(String ipAddress, String email) {
        Instant now = clock.instant();
        AttemptKey key = key(ipAddress, email);
        ArrayDeque<Instant> timestamps = failures.get(key);
        if (timestamps == null) {
            return 0;
        }

        removeExpired(timestamps, now);
        if (timestamps.isEmpty()) {
            failures.remove(key);
            return 0;
        }
        if (timestamps.size() < MAX_FAILURES) {
            return 0;
        }

        long remainingMillis = Duration.between(now, timestamps.peekFirst().plus(WINDOW)).toMillis();
        return Math.max(1, (remainingMillis + 999) / 1000);
    }

    public synchronized void recordFailure(String ipAddress, String email) {
        Instant now = clock.instant();
        AttemptKey key = key(ipAddress, email);
        ArrayDeque<Instant> timestamps = failures.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        removeExpired(timestamps, now);
        timestamps.addLast(now);
    }

    public synchronized void recordSuccess(String ipAddress, String email) {
        failures.remove(key(ipAddress, email));
    }

    public synchronized long retryAfterSecondsForRefresh(String ipAddress) {
        Instant now = clock.instant();
        String key = refreshKey(ipAddress);
        ArrayDeque<Instant> timestamps = refreshFailures.get(key);
        if (timestamps == null) {
            return 0;
        }
        removeExpired(timestamps, now, REFRESH_WINDOW);
        if (timestamps.isEmpty()) {
            refreshFailures.remove(key);
            return 0;
        }
        if (timestamps.size() < MAX_REFRESH_FAILURES) {
            return 0;
        }
        long remainingMillis = Duration.between(now, timestamps.peekFirst().plus(REFRESH_WINDOW)).toMillis();
        return Math.max(1, (remainingMillis + 999) / 1000);
    }

    public synchronized void recordRefreshFailure(String ipAddress) {
        Instant now = clock.instant();
        String key = refreshKey(ipAddress);
        ArrayDeque<Instant> timestamps = refreshFailures.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        removeExpired(timestamps, now, REFRESH_WINDOW);
        timestamps.addLast(now);
    }

    private AttemptKey key(String ipAddress, String email) {
        String normalizedIp = StringUtils.hasText(ipAddress) ? ipAddress.trim() : "unknown";
        String normalizedEmail = StringUtils.hasText(email)
                ? email.trim().toLowerCase(Locale.ROOT)
                : "";
        return new AttemptKey(normalizedIp, normalizedEmail);
    }

    private void removeExpired(ArrayDeque<Instant> timestamps, Instant now) {
        removeExpired(timestamps, now, WINDOW);
    }

    private void removeExpired(ArrayDeque<Instant> timestamps, Instant now, Duration window) {
        Instant cutoff = now.minus(window);
        while (!timestamps.isEmpty() && !timestamps.peekFirst().isAfter(cutoff)) {
            timestamps.removeFirst();
        }
    }

    private String refreshKey(String ipAddress) {
        return StringUtils.hasText(ipAddress) ? ipAddress.trim() : "unknown";
    }

    private record AttemptKey(String ipAddress, String email) {
    }
}
