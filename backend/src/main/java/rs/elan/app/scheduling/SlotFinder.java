package rs.elan.app.scheduling;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import rs.elan.app.staff.Staff;

/**
 * Finds free slots for one treatment from data that is already loaded. The list of offered slots and
 * the check during booking both use it, so they cannot disagree.
 */
class SlotFinder {

    private static final Duration STEP = Duration.ofMinutes(15);

    private final Treatment treatment;
    private final List<Staff> staff;
    private final List<Room> rooms;
    private final List<Device> devices;
    private final Map<Long, List<Interval>> shifts;
    private final List<Absence> absences;
    private final List<Appointment> busy;

    /** Staff, rooms and devices must already be limited to those that suit the treatment. */
    SlotFinder(Treatment treatment, List<Staff> staff, List<Room> rooms, List<Device> devices,
            Map<Long, List<Interval>> shifts, List<Absence> absences, List<Appointment> busy) {
        this.treatment = treatment;
        this.staff = staff;
        this.rooms = rooms;
        this.devices = devices;
        this.shifts = shifts;
        this.absences = absences;
        this.busy = busy;
    }

    /** Free slots every 15 minutes from the start of each shift, one per person and time. */
    List<Slot> all(Instant notBefore) {
        List<Slot> slots = new ArrayList<>();
        for (Staff person : staff) {
            for (Interval shift : shifts.getOrDefault(person.getId(), List.of())) {
                for (Instant start = shift.start(); start.isBefore(shift.end()); start = start.plus(STEP)) {
                    if (!start.isBefore(notBefore)) {
                        slotFor(person, start).ifPresent(slots::add);
                    }
                }
            }
        }
        slots.sort(Comparator.comparing(Slot::startsAt));
        return slots;
    }

    Optional<Slot> at(long staffId, Instant start) {
        return staff.stream().filter(person -> person.getId() == staffId).findFirst()
                .flatMap(person -> slotFor(person, start));
    }

    private Optional<Slot> slotFor(Staff person, Instant start) {
        Instant end = start.plus(treatment.duration());
        if (!isFree(person, new Interval(start, end.plus(treatment.staffBuffer())))) {
            return Optional.empty();
        }
        Interval cleaned = new Interval(start, end.plus(treatment.buffer()));
        for (Room room : rooms) {
            if (busy.stream().anyMatch(a -> a.getRoom().getId().equals(room.getId()) && usesRoomDuring(a, cleaned))) {
                continue;
            }
            if (treatment.getDeviceType() == null) {
                return Optional.of(new Slot(start, person, room, null));
            }
            Optional<Device> device = devices.stream()
                    .filter(d -> d.canBeUsedIn(room))
                    .filter(d -> busy.stream().noneMatch(a -> a.getDevice() != null
                            && a.getDevice().getId().equals(d.getId()) && usesRoomDuring(a, cleaned)))
                    .findFirst();
            if (device.isPresent()) {
                return Optional.of(new Slot(start, person, room, device.get()));
            }
        }
        return Optional.empty();
    }

    private boolean isFree(Staff person, Interval time) {
        return shifts.getOrDefault(person.getId(), List.of()).stream().anyMatch(shift -> shift.contains(time))
                && absences.stream().noneMatch(absence -> absence.getStaffId().equals(person.getId())
                        && absence.interval().overlaps(time))
                && busy.stream().noneMatch(a -> a.getStaff().getId().equals(person.getId())
                        && new Interval(a.getStartsAt(), a.getStaffBlockedUntil()).overlaps(time));
    }

    private static boolean usesRoomDuring(Appointment appointment, Interval time) {
        return new Interval(appointment.getStartsAt(), appointment.getBlockedUntil()).overlaps(time);
    }
}
