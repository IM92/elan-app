package rs.elan.app.scheduling;

import static rs.elan.app.scheduling.AppointmentStatus.BLOCKING;
import static rs.elan.app.scheduling.AppointmentStatus.CANCELLED;
import static rs.elan.app.scheduling.AppointmentStatus.CHECKED_IN;
import static rs.elan.app.scheduling.AppointmentStatus.COMPLETED;
import static rs.elan.app.scheduling.AppointmentStatus.CONFIRMED;
import static rs.elan.app.scheduling.AppointmentStatus.EXPIRED;
import static rs.elan.app.scheduling.AppointmentStatus.HELD;
import static rs.elan.app.scheduling.AppointmentStatus.NO_SHOW;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rs.elan.app.audit.AuditLog.Action;
import rs.elan.app.audit.AuditLog.EntityType;
import rs.elan.app.audit.AuditService;
import rs.elan.app.audit.Change;
import rs.elan.app.clients.Client;
import rs.elan.app.clients.ClientService;
import rs.elan.app.common.ApiException;
import rs.elan.app.common.ClinicTime;
import rs.elan.app.staff.Staff;
import rs.elan.app.staff.StaffDirectory;

/** Every change to an appointment goes through here, one at a time, and is written to the audit log. */
@Service
@Transactional
class BookingService {

    private static final Duration HOLD_DURATION = Duration.ofMinutes(10);

    private final AppointmentRepository appointments;
    private final TreatmentRepository treatments;
    private final SameDayApprovalRepository approvals;
    private final AvailabilityService availability;
    private final ClientService clients;
    private final StaffDirectory staff;
    private final AuditService audit;
    private final Clock clock;

    BookingService(AppointmentRepository appointments, TreatmentRepository treatments,
            SameDayApprovalRepository approvals, AvailabilityService availability, ClientService clients,
            StaffDirectory staff, AuditService audit, Clock clock) {
        this.appointments = appointments;
        this.treatments = treatments;
        this.approvals = approvals;
        this.availability = availability;
        this.clients = clients;
        this.staff = staff;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    List<AppointmentResponse> list(DateRange range) {
        return appointments.findAllByStartsAtLessThanAndEndsAtGreaterThanOrderByStartsAt(range.end(), range.start())
                .stream().map(AppointmentResponse::of).toList();
    }

    /** Everything the client has or had with us, the latest first. Slots that were only held do not count. */
    @Transactional(readOnly = true)
    List<AppointmentResponse> ofClient(long clientId) {
        clients.get(clientId);
        return appointments.findAllByClientIdAndStatusNotOrderByStartsAtDesc(clientId, EXPIRED).stream()
                .map(AppointmentResponse::of).toList();
    }

    /** What clients booked, moved or cancelled themselves and nobody at the reception has noticed yet. */
    @Transactional(readOnly = true)
    List<AppointmentResponse> unseen() {
        return appointments.findUnseen(clock.instant()).stream()
                .map(AppointmentResponse::of).toList();
    }

    AppointmentResponse markSeen(long id) {
        startChange();
        Appointment appointment = find(id);
        Map<String, String> before = appointment.snapshot();
        appointment.markSeen();
        return save(appointment, before);
    }

    AppointmentResponse markInformed(long id) {
        startChange();
        Appointment appointment = find(id);
        Map<String, String> before = appointment.snapshot();
        appointment.markInformed();
        return save(appointment, before);
    }

    /**
     * Refuses what somebody without any past visit could not book. Asked before looking at who it is, so that
     * the answer says nothing about the person. Other bookings wait until the transaction ends.
     */
    void requireFreeForNewClient(long treatmentId, long staffId, Instant startsAt) {
        startChange();
        Treatment treatment = activeTreatment(treatmentId);
        if (treatment.isRequiresPriorConsultation()) {
            throw ApiException.conflict("error.consultation-required");
        }
        findFreeSlot(treatment, staffId, startsAt, null);
    }

    /**
     * Keeps the slot for 10 minutes. Room and device are chosen here. {@code createdById} is null when
     * the client books in the website chat.
     */
    AppointmentResponse hold(long clientId, long treatmentId, long staffId, Instant startsAt, AppointmentSource source,
            Long createdById) {
        startChange();
        Client client = clients.get(clientId);
        Treatment treatment = activeTreatment(treatmentId);
        if (treatment.isRequiresPriorConsultation() && !appointments.hadConsultation(clientId)) {
            throw ApiException.conflict("error.consultation-required");
        }
        Slot slot = findSlot(client, treatment, staffId, startsAt, null);
        Staff createdBy = createdById == null ? null : staff.get(createdById);
        Appointment appointment = appointments.saveAndFlush(Appointment.held(client, treatment, slot, source,
                createdBy, clock.instant().plus(HOLD_DURATION)));
        audit.record(Action.CREATED, EntityType.APPOINTMENT, appointment.getId(),
                Change.between(Map.of(), appointment.snapshot()));
        return AppointmentResponse.of(appointment);
    }

    // An expired hold must stay marked as expired although the caller gets an error.
    @Transactional(noRollbackFor = ApiException.class)
    AppointmentResponse confirm(long id) {
        startChange();
        Appointment appointment = find(id);
        if (appointment.getStatus() == EXPIRED) {
            throw ApiException.conflict("error.hold-expired");
        }
        return changeStatus(appointment, CONFIRMED, HELD);
    }

    AppointmentResponse checkIn(long id) {
        startChange();
        return changeStatus(find(id), CHECKED_IN, CONFIRMED);
    }

    /** {@code clientInformed} is false when the clinic cancels and still has to tell the client. */
    AppointmentResponse cancel(long id, boolean clientInformed) {
        startChange();
        Appointment appointment = find(id);
        requireStatus(appointment, HELD, CONFIRMED, CHECKED_IN);
        Map<String, String> before = appointment.snapshot();
        if (appointment.getStatus() == CONFIRMED) {
            appointment.changedByClinic(clientInformed);
        }
        appointment.changeStatus(CANCELLED);
        return save(appointment, before);
    }

    AppointmentResponse cancelByClient(long id) {
        startChange();
        Appointment appointment = find(id);
        requireStatus(appointment, HELD, CONFIRMED);
        Map<String, String> before = appointment.snapshot();
        if (appointment.getStatus() == CONFIRMED) {
            appointment.changedByClient(ClientAction.CANCELLED);
        }
        appointment.changeStatus(CANCELLED);
        return save(appointment, before);
    }

    AppointmentResponse markNoShow(long id) {
        startChange();
        Appointment appointment = find(id);
        if (appointment.getStartsAt().isAfter(clock.instant())) {
            throw ApiException.conflict("error.not-started");
        }
        return changeStatus(appointment, NO_SHOW, CONFIRMED);
    }

    /** Cleaning starts at the real end of the visit, so room, device and person are blocked from then on. */
    AppointmentResponse complete(long id) {
        startChange();
        Appointment appointment = find(id);
        requireStatus(appointment, CHECKED_IN);
        Map<String, String> before = appointment.snapshot();
        Instant now = clock.instant();
        // A visit finished before its planned start keeps its planned times.
        if (now.isAfter(appointment.getStartsAt())) {
            Treatment treatment = appointment.getTreatment();
            // After a late finish the next visit is already booked, so the block can only reach up to it.
            Instant blockedUntil = earlier(now.plus(treatment.buffer()),
                    appointments.nextStartInRoomOrDevice(appointment, BLOCKING));
            Instant staffBlockedUntil = earlier(now.plus(treatment.staffBuffer()),
                    appointments.nextStartForStaff(appointment, BLOCKING));
            appointment.finishedAt(now, blockedUntil, staffBlockedUntil);
        }
        appointment.changeStatus(COMPLETED);
        return save(appointment, before);
    }

    /**
     * Moves a held or confirmed appointment to another time or person; a hold keeps its deadline.
     * {@code clientInformed} is false when somebody still has to tell the client.
     */
    AppointmentResponse move(long id, long staffId, Instant startsAt, long version, boolean clientInformed) {
        return move(id, staffId, startsAt, version, appointment -> appointment.changedByClinic(clientInformed));
    }

    AppointmentResponse moveByClient(long id, long staffId, Instant startsAt, long version) {
        return move(id, staffId, startsAt, version,
                appointment -> appointment.changedByClient(ClientAction.MOVED));
    }

    private AppointmentResponse move(long id, long staffId, Instant startsAt, long version,
            Consumer<Appointment> whenConfirmed) {
        startChange();
        Appointment appointment = find(id);
        if (appointment.getVersion() != version) {
            throw new ObjectOptimisticLockingFailureException(Appointment.class, id);
        }
        requireStatus(appointment, HELD, CONFIRMED);
        Map<String, String> before = appointment.snapshot();
        appointment.moveTo(findSlot(appointment.getClient(), appointment.getTreatment(), staffId, startsAt, id));
        if (appointment.getStatus() == CONFIRMED) {
            whenConfirmed.accept(appointment);
        }
        return save(appointment, before);
    }

    /** Approving the same thing twice changes nothing. */
    SameDayApproval approveSameDay(long clientId, long treatmentId, LocalDate day, long doctorId) {
        startChange();
        clients.get(clientId);
        if (!treatments.existsById(treatmentId)) {
            throw ApiException.notFound();
        }
        return approvals.findByClientIdAndTreatmentIdAndDay(clientId, treatmentId, day).orElseGet(() -> {
            SameDayApproval approval = approvals.save(
                    new SameDayApproval(clientId, treatmentId, day, doctorId, clock.instant()));
            audit.record(Action.CREATED, EntityType.SAME_DAY_APPROVAL, approval.getId(),
                    Change.between(Map.of(), approval.snapshot()));
            return approval;
        });
    }

    void expireHolds() {
        startChange();
    }

    /**
     * Waits for other changes to finish, then releases lapsed holds. Without that they would block their
     * slot in the database until the scheduled job runs.
     */
    private void startChange() {
        appointments.lockChanges();
        for (Appointment hold : appointments.findAllByStatusAndExpiresAtLessThanEqual(HELD, clock.instant())) {
            Map<String, String> before = hold.snapshot();
            hold.changeStatus(EXPIRED);
            audit.recordBySystem(Action.UPDATED, EntityType.APPOINTMENT, hold.getId(),
                    Change.between(before, hold.snapshot()));
        }
        appointments.flush();
    }

    private Slot findSlot(Client client, Treatment treatment, long staffId, Instant startsAt, Long appointmentId) {
        // Checked first, so that nobody asks a doctor to approve a slot that is not free anyway.
        Slot slot = findFreeSlot(treatment, staffId, startsAt, appointmentId);
        LocalDate day = ClinicTime.dayOf(startsAt);
        boolean hasAnother = appointments.clientHasAnother(client.getId(), appointmentId == null ? 0 : appointmentId,
                BLOCKING, ClinicTime.startOf(day), ClinicTime.startOf(day.plusDays(1)));
        if (hasAnother && approvals.findByClientIdAndTreatmentIdAndDay(client.getId(), treatment.getId(), day)
                .isEmpty()) {
            throw ApiException.conflict("error.same-day-approval-required");
        }
        return slot;
    }

    private Slot findFreeSlot(Treatment treatment, long staffId, Instant startsAt, Long appointmentId) {
        if (startsAt.isBefore(clock.instant())) {
            throw ApiException.conflict("error.slot-in-past");
        }
        return availability.freeSlotAt(treatment, staffId, startsAt, appointmentId)
                .orElseThrow(() -> ApiException.conflict("error.slot-taken"));
    }

    private Treatment activeTreatment(long id) {
        Treatment treatment = treatments.findById(id).orElseThrow(ApiException::notFound);
        if (!treatment.isActive()) {
            throw ApiException.conflict("error.inactive");
        }
        return treatment;
    }

    private AppointmentResponse changeStatus(Appointment appointment, AppointmentStatus to, AppointmentStatus... from) {
        requireStatus(appointment, from);
        Map<String, String> before = appointment.snapshot();
        appointment.changeStatus(to);
        return save(appointment, before);
    }

    private AppointmentResponse save(Appointment appointment, Map<String, String> before) {
        appointments.saveAndFlush(appointment);
        Map<String, Change> changes = Change.between(before, appointment.snapshot());
        if (!changes.isEmpty()) {
            audit.record(Action.UPDATED, EntityType.APPOINTMENT, appointment.getId(), changes);
        }
        return AppointmentResponse.of(appointment);
    }

    private static void requireStatus(Appointment appointment, AppointmentStatus... allowed) {
        if (!List.of(allowed).contains(appointment.getStatus())) {
            throw ApiException.conflict("error.appointment-status");
        }
    }

    private static Instant earlier(Instant time, Optional<Instant> limit) {
        return limit.filter(time::isAfter).orElse(time);
    }

    private Appointment find(long id) {
        return appointments.findById(id).orElseThrow(ApiException::notFound);
    }
}
