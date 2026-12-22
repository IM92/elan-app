package rs.elan.app.scheduling;

import java.time.Instant;
import java.time.LocalDate;
import java.util.stream.Stream;
import rs.elan.app.common.ApiException;
import rs.elan.app.common.ClinicTime;

/** A range of clinic days, both ends included, short enough to load at once. */
record DateRange(LocalDate from, LocalDate to) {

    private static final int MAX_DAYS = 31;

    DateRange {
        if (to.isBefore(from) || to.isAfter(from.plusDays(MAX_DAYS - 1))) {
            throw ApiException.invalidField("to", "validation.date-range");
        }
    }

    Instant start() {
        return ClinicTime.startOf(from);
    }

    Instant end() {
        return ClinicTime.startOf(to.plusDays(1));
    }

    Stream<LocalDate> days() {
        return from.datesUntil(to.plusDays(1));
    }
}
