package rs.elan.app.scheduling;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rs.elan.app.common.ApiException;
import rs.elan.app.common.ClinicTime;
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

    List<Slot> freeSlots(long treatmentId, DateRange range) {
        Treatment treatment = treatments.findById(treatmentId).orElseThrow(ApiException::notFound);
        if (!treatment.isActive()) {
            return List.of();
        }
        return finder(treatment, range, null).all(clock.instant());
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
