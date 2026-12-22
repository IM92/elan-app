package rs.elan.app.scheduling;

import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

/** A stretch of time that includes its start and excludes its end, like tstzrange in the database. */
record Interval(Instant start, Instant end) {

    boolean overlaps(Interval other) {
        return start.isBefore(other.end) && other.start.isBefore(end);
    }

    /** What is left of this interval, in order. */
    List<Interval> without(Interval other) {
        if (!overlaps(other)) {
            return List.of(this);
        }
        return Stream.of(new Interval(start, other.start), new Interval(other.end, end))
                .filter(part -> part.start.isBefore(part.end))
                .toList();
    }

    boolean contains(Interval other) {
        return !other.start.isBefore(start) && !other.end.isAfter(end);
    }
}
