package rs.elan.app.scheduling;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rs.elan.app.common.ApiException;
import rs.elan.app.common.ClinicTime;
import rs.elan.app.staff.Role;
import rs.elan.app.staff.Staff;
import rs.elan.app.staff.StaffDirectory;

@Service
@Transactional(readOnly = true)
class AvailabilityService {

    /** Longer than any treatment with its buffers, so that no relevant neighbour is missed. */
    private static final Duration MARGIN = Duration.ofDays(1);

    private final TreatmentRepository treatments;
    private final RoomRepository rooms;
    private final DeviceRepository devices;
    private final AppointmentRepository appointments;
    private final WorkingTimeService workingTime;
    private final StaffDirectory staff;
    private final Clock clock;

    AvailabilityService(TreatmentRepository treatments, RoomRepository rooms, DeviceRepository devices,
            AppointmentRepository appointments, WorkingTimeService workingTime, StaffDirectory staff, Clock clock) {
        this.treatments = treatments;
        this.rooms = rooms;
        this.devices = devices;
        this.appointments = appointments;
        this.workingTime = workingTime;
        this.staff = staff;
        this.clock = clock;
    }

    /** Everyone who can perform some treatment, with their working time: the people the calendar shows. */
    Map<Staff, List<Interval>> workingTimes(DateRange range) {
        Set<Role> roles = treatments.findAll().stream().filter(Treatment::isActive)
                .flatMap(treatment -> treatment.getPerformedBy().stream()).collect(Collectors.toSet());
        Map<Long, List<Interval>> shifts = workingTime.shifts(range);
        List<Absence> absences = workingTime.absences(range);
        Map<Staff, List<Interval>> result = new LinkedHashMap<>();
        for (Staff person : staff.activeWithAnyRole(roles)) {
            result.put(person, WorkingTimeService.workingTime(person.getId(), shifts, absences));
        }
        return result;
    }

    /** When moving an appointment, its own current slot counts as free. */
    List<Slot> freeSlots(long treatmentId, DateRange range, Long movingAppointmentId) {
        Treatment treatment = treatments.findById(treatmentId).orElseThrow(ApiException::notFound);
        if (!treatment.isActive()) {
            return List.of();
        }
        return finder(treatment, range, movingAppointmentId).all(clock.instant());
    }

    /** The slot at exactly this time, or empty when anything about it is taken. */
    Optional<Slot> freeSlotAt(Treatment treatment, long staffId, Instant startsAt, Long exceptAppointmentId) {
        LocalDate day = ClinicTime.dayOf(startsAt);
        return finder(treatment, new DateRange(day, day), exceptAppointmentId).at(staffId, startsAt);
    }

    private SlotFinder finder(Treatment treatment, DateRange range, Long exceptAppointmentId) {
        List<Appointment> busy = appointments.findBusy(AppointmentStatus.BLOCKING, range.start().minus(MARGIN),
                        range.end().plus(MARGIN), clock.instant()).stream()
                .filter(appointment -> !appointment.getId().equals(exceptAppointmentId))
                .toList();
        return new SlotFinder(treatment,
                staff.activeWithAnyRole(treatment.getPerformedBy()),
                rooms.findAllByActiveTrueAndRoomTypeOrderByName(treatment.getRoomType()),
                treatment.getDeviceType() == null ? List.of()
                        : devices.findAllByActiveTrueAndDeviceTypeOrderByName(treatment.getDeviceType()),
                workingTime.shifts(range),
                workingTime.absences(range),
                busy);
    }
}
