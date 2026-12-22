package rs.elan.app.scheduling;

import java.time.Instant;

/** A stretch of time that includes its start and excludes its end, like tstzrange in the database. */
record Interval(Instant start, Instant end) {

    boolean overlaps(Interval other) {
        return start.isBefore(other.end) && other.start.isBefore(end);
    }

    boolean contains(Interval other) {
        return !other.start.isBefore(start) && !other.end.isAfter(end);
    }
}
