package rs.elan.app.common;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/** Allows each key a number of calls per period. Kept in memory, which is enough for one server. */
public class RateLimiter {

    private final int limit;
    private final Duration period;
    private final Clock clock;
    private final Map<String, Deque<Instant>> calls = new HashMap<>();

    public RateLimiter(int limit, Duration period, Clock clock) {
        this.limit = limit;
        this.period = period;
        this.clock = clock;
    }

    public void check(String key) {
        if (!tryAcquire(key)) {
            throw ApiException.tooManyRequests();
        }
    }

    /** Counts a call, or returns false and counts nothing when the limit is reached. */
    public synchronized boolean tryAcquire(String key) {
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
            return false;
        }
        times.addLast(now);
        return true;
    }

    /** Takes the latest counted call back. */
    public synchronized void release(String key) {
        Deque<Instant> times = calls.get(key);
        if (times != null) {
            times.pollLast();
        }
    }

    /** Forgets all calls of this key. */
    public synchronized void reset(String key) {
        calls.remove(key);
    }
}
