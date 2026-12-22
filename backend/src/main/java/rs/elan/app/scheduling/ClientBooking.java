package rs.elan.app.scheduling;

import static rs.elan.app.scheduling.AppointmentStatus.CONFIRMED;
import static rs.elan.app.scheduling.AppointmentStatus.HELD;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rs.elan.app.clients.Client;
import rs.elan.app.clients.ClientService;
import rs.elan.app.clients.Language;
import rs.elan.app.common.ApiException;

/**
 * What clients may do themselves, for example in the website chat. All rules of {@link BookingService}
 * apply; in addition a client only reaches their own upcoming appointments and cannot collect slots.
 */
@Service
@Transactional
public class ClientBooking {

    private static final int MAX_UPCOMING = 3;
    private static final Set<AppointmentStatus> OPEN = Set.of(HELD, CONFIRMED);

    /** {@code name} is Serbian; the others are null until the clinic adds them. */
    public record TreatmentInfo(long id, String name, @Schema(types = {"string", "null"}) String nameEn,
            @Schema(types = {"string", "null"}) String nameRu, @Schema(types = {"string", "null"}) String nameUk,
            int durationMin, boolean consultation,
            boolean requiresPriorConsultation) {
    }

    public record FreeSlot(long staffId, String staffName, Instant startsAt) {
    }

    public record OwnAppointment(long id, String treatmentName, String staffName, Instant startsAt,
            boolean confirmed) {
    }

    private final BookingService bookings;
    private final AvailabilityService availability;
    private final CatalogService catalog;
    private final AppointmentRepository appointments;
    private final ClientService clients;
    private final Clock clock;
    /** Whoever books themselves must leave the clinic this much time to notice. */
    private final Duration minimumNotice;

    ClientBooking(BookingService bookings, AvailabilityService availability, CatalogService catalog,
            AppointmentRepository appointments, ClientService clients, Clock clock,
            @Value("${elan.booking-minimum-notice}") Duration minimumNotice) {
        this.bookings = bookings;
        this.availability = availability;
        this.catalog = catalog;
        this.appointments = appointments;
        this.clients = clients;
        this.clock = clock;
        this.minimumNotice = minimumNotice;
    }

    @Transactional(readOnly = true)
    public List<TreatmentInfo> treatments() {
        return catalog.treatments().stream().filter(Treatment::isActive)
                .map(t -> new TreatmentInfo(t.getId(), t.getName(), t.getTranslations().nameEn(),
                        t.getTranslations().nameRu(), t.getTranslations().nameUk(), (int) t.duration().toMinutes(),
                        t.isConsultation(), t.isRequiresPriorConsultation()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<FreeSlot> freeSlots(long treatmentId, LocalDate from, LocalDate to) {
        return availability.freeSlots(treatmentId, new DateRange(from, to), null).stream()
                .filter(slot -> !isTooSoon(slot.startsAt()))
                .map(slot -> new FreeSlot(slot.staff().getId(), slot.staff().getFullName(), slot.startsAt()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<OwnAppointment> upcoming(long clientId) {
        Instant now = clock.instant();
        return open(clientId).stream().filter(appointment -> !appointment.isExpiredHoldAt(now))
                .map(a -> new OwnAppointment(a.getId(), a.getTreatment().getName(), a.getStaff().getFullName(),
                        a.getStartsAt(), a.getStatus() == CONFIRMED))
                .toList();
    }

    /** Lets go of whatever the client was holding before, so that one person holds one slot at a time. */
    public OwnAppointment hold(long clientId, long treatmentId, long staffId, Instant startsAt,
            AppointmentSource source) {
        requireNotice(startsAt);
        bookings.expireHolds();
        for (Appointment appointment : open(clientId)) {
            if (appointment.getStatus() == HELD) {
                bookings.cancelByClient(appointment.getId());
            }
        }
        if (open(clientId).size() >= MAX_UPCOMING) {
            throw ApiException.conflict("error.too-many-appointments");
        }
        return of(bookings.hold(clientId, treatmentId, staffId, startsAt, source, null));
    }

    /**
     * Holds and confirms in one step for a new client, who leaves nothing behind when the slot is refused.
     * Someone already known is sent to the reception, without saying why: anybody can type a phone number.
     * What is wrong with the slot is said first, to everybody alike, so a number cannot be looked up for free.
     */
    public OwnAppointment book(String firstName, String lastName, String phone, Language language,
            boolean reminderConsent, long treatmentId, long staffId, Instant startsAt, AppointmentSource source) {
        requireFreeForNewClient(treatmentId, staffId, startsAt);
        Client client = clients.register(firstName, lastName, phone, language, reminderConsent)
                .orElseThrow(() -> ApiException.conflict("error.reception-only"));
        return confirm(client.getId(), hold(client.getId(), treatmentId, staffId, startsAt, source).id());
    }

    /**
     * To be called before {@link ClientService#register}, in the same transaction. Bookings then wait for each
     * other, so that the same phone number sent several times at once becomes one client.
     */
    public void requireFreeForNewClient(long treatmentId, long staffId, Instant startsAt) {
        requireNotice(startsAt);
        bookings.requireFreeForNewClient(treatmentId, staffId, startsAt);
    }

    // As in BookingService: an expired hold must stay marked as expired although the caller gets an error.
    @Transactional(noRollbackFor = ApiException.class)
    public OwnAppointment confirm(long clientId, long appointmentId) {
        requireOwn(clientId, appointmentId);
        return of(bookings.confirm(appointmentId));
    }

    public OwnAppointment move(long clientId, long appointmentId, long staffId, Instant startsAt) {
        requireNotice(startsAt);
        Appointment appointment = requireUpcoming(clientId, appointmentId);
        return of(bookings.moveByClient(appointmentId, staffId, startsAt, appointment.getVersion()));
    }

    public void cancel(long clientId, long appointmentId) {
        requireUpcoming(clientId, appointmentId);
        bookings.cancelByClient(appointmentId);
    }

    private List<Appointment> open(long clientId) {
        return appointments.findAllByClientIdAndStatusInAndStartsAtAfterOrderByStartsAt(clientId, OPEN,
                clock.instant());
    }

    private void requireNotice(Instant startsAt) {
        // A slot in the past gets its own explanation further on.
        if (startsAt.isAfter(clock.instant()) && isTooSoon(startsAt)) {
            throw ApiException.conflict("error.short-notice");
        }
    }

    private boolean isTooSoon(Instant startsAt) {
        return startsAt.isBefore(clock.instant().plus(minimumNotice));
    }

    /** Someone else's appointment looks the same as one that does not exist. */
    private Appointment requireOwn(long clientId, long appointmentId) {
        return appointments.findById(appointmentId)
                .filter(appointment -> appointment.getClient().getId() == clientId)
                .orElseThrow(ApiException::notFound);
    }

    private Appointment requireUpcoming(long clientId, long appointmentId) {
        Appointment appointment = requireOwn(clientId, appointmentId);
        if (!OPEN.contains(appointment.getStatus()) || !appointment.getStartsAt().isAfter(clock.instant())) {
            throw ApiException.conflict("error.appointment-status");
        }
        return appointment;
    }

    private static OwnAppointment of(AppointmentResponse a) {
        return new OwnAppointment(a.id(), a.treatmentName(), a.staffName(), a.startsAt(), a.status() == CONFIRMED);
    }
}
