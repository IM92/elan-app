package rs.elan.app.messaging;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import rs.elan.app.common.ApiException;

/** Allows each key a number of calls per period. Kept in memory, which is enough for one server. */
class RateLimiter {

    private final int limit;
    private final Duration period;
    private final Clock clock;
    private final Map<String, Deque<Instant>> calls = new HashMap<>();

    RateLimiter(int limit, Duration period, Clock clock) {
        this.limit = limit;
        this.period = period;
        this.clock = clock;
    }

    synchronized void check(String key) {
        Instant now = clock.instant();
        Instant start = now.minus(period);
        calls.values().removeIf(times -> {
            while (!times.isEmpty() && !times.peekFirst().isAfter(start)) {
                times.removeFirst();
            }
            return times.isEmpty();
        });
        Deque<Instant> times = calls.computeIfAbsent(key, k -> new ArrayDeque<>());
        if (times.size() >= limit) {
            throw ApiException.tooManyRequests();
        }
        times.addLast(now);
    }
}
