package rs.elan.app.scheduling;

import java.util.EnumSet;
import java.util.Set;

public enum AppointmentStatus {

    /** A slot offered to a client; it lapses at expiresAt unless confirmed. */
    HELD,
    CONFIRMED,
    CHECKED_IN,
    COMPLETED,
    CANCELLED,
    NO_SHOW,
    EXPIRED;

    /** Statuses that keep others out of the slot. The exclusion constraints in V2 list the same ones. */
    static final Set<AppointmentStatus> BLOCKING = EnumSet.of(HELD, CONFIRMED, CHECKED_IN, COMPLETED);
}
