package rs.elan.app.scheduling;

import java.time.Instant;
import rs.elan.app.staff.Staff;

/** A start time with a free person, room and (when the treatment needs one) device. */
record Slot(Instant startsAt, Staff staff, Room room, Device device) {
}
