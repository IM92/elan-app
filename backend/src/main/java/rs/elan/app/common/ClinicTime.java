package rs.elan.app.common;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** Times are stored in UTC; days and working hours follow the clock on the clinic's wall. */
public final class ClinicTime {

    public static final ZoneId ZONE = ZoneId.of("Europe/Belgrade");

    private ClinicTime() {
    }

    public static LocalDate dayOf(Instant instant) {
        return instant.atZone(ZONE).toLocalDate();
    }

    public static Instant startOf(LocalDate day) {
        return day.atStartOfDay(ZONE).toInstant();
    }
}
