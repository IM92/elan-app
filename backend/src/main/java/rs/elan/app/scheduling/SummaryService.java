package rs.elan.app.scheduling;

import static rs.elan.app.scheduling.AppointmentStatus.CHECKED_IN;
import static rs.elan.app.scheduling.AppointmentStatus.COMPLETED;
import static rs.elan.app.scheduling.AppointmentStatus.CONFIRMED;
import static rs.elan.app.scheduling.AppointmentStatus.NO_SHOW;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rs.elan.app.scheduling.AppointmentSummary.RoomUse;

@Service
class SummaryService {

    private final AppointmentRepository appointments;
    private final RoomRepository rooms;
    private final AvailabilityService availability;
    private final Clock clock;

    SummaryService(AppointmentRepository appointments, RoomRepository rooms, AvailabilityService availability,
            Clock clock) {
        this.appointments = appointments;
        this.rooms = rooms;
        this.availability = availability;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    AppointmentSummary summary(DateRange range) {
        Instant now = clock.instant();
        List<Appointment> all = appointments
                .findAllByStartsAtLessThanAndEndsAtGreaterThanOrderByStartsAt(range.end(), range.start());
        List<Appointment> booked = withStatus(all, CONFIRMED, CHECKED_IN, COMPLETED);
        long unclosed = withStatus(all, CONFIRMED, CHECKED_IN).stream().filter(a -> a.getEndsAt().isBefore(now))
                .count();
        Map<Long, Long> used = booked.stream().collect(Collectors.groupingBy(a -> a.getRoom().getId(),
                Collectors.summingLong(a -> Duration.between(a.getStartsAt(), a.getBlockedUntil()).toMinutes())));
        List<RoomUse> roomUse = rooms.findAll().stream()
                .filter(room -> room.isActive() || used.containsKey(room.getId()))
                .sorted(Comparator.comparing(Room::getName))
                .map(room -> new RoomUse(room.getId(), room.getName(), used.getOrDefault(room.getId(), 0L)))
                .toList();
        return new AppointmentSummary(booked.size(), withStatus(all, COMPLETED).size(),
                appointments.countCancelled(range.start(), range.end()), withStatus(all, NO_SHOW).size(), (int) unclosed,
                minutesCovered(availability.workingTimes(range).values().stream().flatMap(Collection::stream)
                        .toList()), roomUse);
    }

    private static List<Appointment> withStatus(List<Appointment> appointments, AppointmentStatus... statuses) {
        return appointments.stream().filter(a -> List.of(statuses).contains(a.getStatus())).toList();
    }

    /** Time in which several people work counts once. */
    private static long minutesCovered(List<Interval> intervals) {
        long minutes = 0;
        Instant covered = Instant.MIN;
        for (Interval interval : intervals.stream().sorted(Comparator.comparing(Interval::start)).toList()) {
            Instant start = interval.start().isBefore(covered) ? covered : interval.start();
            if (start.isBefore(interval.end())) {
                minutes += Duration.between(start, interval.end()).toMinutes();
                covered = interval.end();
            }
        }
        return minutes;
    }
}
