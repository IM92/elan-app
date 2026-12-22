package rs.elan.app.scheduling;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rs.elan.app.common.ApiException;
import rs.elan.app.common.ClinicTime;
import rs.elan.app.staff.StaffDirectory;

/** Changes here affect future bookings only; appointments that already exist stay as they are. */
@Service
@Transactional
class WorkingTimeService {

    private final WorkingHoursRepository hours;
    private final AbsenceRepository absences;
    private final ClosureRepository closures;
    private final StaffDirectory staff;

    WorkingTimeService(WorkingHoursRepository hours, AbsenceRepository absences, ClosureRepository closures,
            StaffDirectory staff) {
        this.hours = hours;
        this.absences = absences;
        this.closures = closures;
        this.staff = staff;
    }

    @Transactional(readOnly = true)
    List<WorkingHours> workingHours(long staffId) {
        staff.get(staffId);
        return hours.findAllByStaffId(staffId);
    }

    List<WorkingHours> replaceWorkingHours(long staffId, List<WorkingHours> week) {
        staff.get(staffId);
        for (WorkingHours shift : week) {
            if (!shift.getStartsAt().isBefore(shift.getEndsAt())) {
                throw ApiException.invalidField("shifts", "validation.period");
            }
            boolean overlaps = week.stream().anyMatch(other -> other != shift
                    && other.getDayOfWeek() == shift.getDayOfWeek()
                    && other.getStartsAt().isBefore(shift.getEndsAt())
                    && shift.getStartsAt().isBefore(other.getEndsAt()));
            if (overlaps) {
                throw ApiException.invalidField("shifts", "validation.hours-overlap");
            }
        }
        hours.deleteAllInBatch(hours.findAllByStaffId(staffId));
        return hours.saveAllAndFlush(week);
    }

    /** The shifts of each person in the period, without the days on which the clinic is closed. */
    @Transactional(readOnly = true)
    Map<Long, List<Interval>> shifts(DateRange range) {
        List<Closure> closed = closures.findAll();
        List<LocalDate> openDays = range.days()
                .filter(day -> closed.stream().noneMatch(closure -> closure.covers(day)))
                .toList();
        return hours.findAll().stream().collect(Collectors.groupingBy(WorkingHours::getStaffId,
                Collectors.flatMapping(shift -> openDays.stream()
                        .filter(day -> day.getDayOfWeek() == shift.getDayOfWeek())
                        .map(shift::on), Collectors.toList())));
    }

    /** The time in which a person really works: shifts without closed days and absences, in order. */
    static List<Interval> workingTime(long staffId, Map<Long, List<Interval>> shifts, List<Absence> absent) {
        Stream<Interval> time = shifts.getOrDefault(staffId, List.of()).stream();
        for (Absence absence : absent) {
            if (absence.getStaffId() == staffId) {
                time = time.flatMap(interval -> interval.without(absence.interval()).stream());
            }
        }
        return time.sorted(Comparator.comparing(Interval::start)).toList();
    }

    /** Tells whether the person of an appointment is working then and the clinic is open. */
    @Transactional(readOnly = true)
    Predicate<Appointment> takesPlace(Instant from) {
        Map<Long, List<WorkingHours>> shifts = hours.findAll().stream()
                .collect(Collectors.groupingBy(WorkingHours::getStaffId));
        List<Closure> closed = closures.findAll();
        List<Absence> absent = absences.findAllByEndsAtAfter(from);
        return appointment -> {
            LocalDate day = ClinicTime.dayOf(appointment.getStartsAt());
            Interval visit = new Interval(appointment.getStartsAt(), appointment.getEndsAt());
            long staffId = appointment.getStaff().getId();
            return appointment.getStaff().isActive()
                    && closed.stream().noneMatch(closure -> closure.covers(day))
                    && shifts.getOrDefault(staffId, List.of()).stream()
                            .anyMatch(shift -> shift.getDayOfWeek() == day.getDayOfWeek()
                                    && shift.on(day).contains(visit))
                    && absent.stream().noneMatch(absence -> absence.getStaffId() == staffId
                            && absence.interval().overlaps(visit));
        };
    }

    @Transactional(readOnly = true)
    List<Absence> absences(DateRange range) {
        return absences.findAllByEndsAtAfterAndStartsAtBeforeOrderByStartsAt(range.start(), range.end());
    }

    Absence createAbsence(long staffId, Instant startsAt, Instant endsAt) {
        staff.get(staffId);
        if (!startsAt.isBefore(endsAt)) {
            throw ApiException.invalidField("endsAt", "validation.period");
        }
        return absences.save(new Absence(staffId, startsAt, endsAt));
    }

    void deleteAbsence(long id) {
        absences.deleteById(id);
    }

    @Transactional(readOnly = true)
    List<Closure> closures() {
        return closures.findAllByOrderByFirstDay();
    }

    Closure createClosure(LocalDate firstDay, LocalDate lastDay, String reason) {
        if (lastDay.isBefore(firstDay)) {
            throw ApiException.invalidField("lastDay", "validation.period");
        }
        return closures.save(new Closure(firstDay, lastDay, reason));
    }

    void deleteClosure(long id) {
        closures.deleteById(id);
    }
}
