package rs.elan.app.scheduling;

import static rs.elan.app.scheduling.AppointmentStatus.BLOCKING;
import static rs.elan.app.scheduling.AppointmentStatus.CANCELLED;
import static rs.elan.app.scheduling.AppointmentStatus.CONFIRMED;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rs.elan.app.clients.Client;
import rs.elan.app.clients.ClientTexts;
import rs.elan.app.clients.Language;
import rs.elan.app.common.ApiException;
import rs.elan.app.common.ClinicTime;

/**
 * Which clients the reception has to call, and what to tell them. It only prepares the text: a person reads it
 * and passes it on.
 */
@Service
@Transactional(readOnly = true)
class ClientNoticeService {

    private static final int DAYS_AHEAD = 30;
    private static final int OFFERS = 3;

    /** @param offers free slots the text names; empty when the client only has to hear about the change */
    record Notice(Client client, String text, List<Slot> offers) {
    }

    private final AppointmentRepository appointments;
    private final AvailabilityService availability;
    private final WorkingTimeService workingTime;
    private final ClientTexts texts;
    private final Clock clock;
    private final Duration minimumNotice;

    ClientNoticeService(AppointmentRepository appointments, AvailabilityService availability,
            WorkingTimeService workingTime, ClientTexts texts, Clock clock,
            @Value("${elan.booking-minimum-notice}") Duration minimumNotice) {
        this.appointments = appointments;
        this.availability = availability;
        this.workingTime = workingTime;
        this.texts = texts;
        this.clock = clock;
        this.minimumNotice = minimumNotice;
    }

    /**
     * Confirmed appointments that cannot take place, because the clinic is closed or the person is not working
     * then. Worked out each time, so the list is right again as soon as an absence is removed.
     */
    List<AppointmentResponse> impossible() {
        Predicate<Appointment> possible = workingTime.takesPlace(clock.instant());
        return appointments.findAllByStatusAndStartsAtAfterOrderByStartsAt(CONFIRMED, clock.instant()).stream()
                .filter(possible.negate()).map(AppointmentResponse::of).toList();
    }

    /** What the clinic cancelled or moved without the client knowing yet. */
    List<AppointmentResponse> toInform() {
        return appointments.findAllByInformClientTrueAndEndsAtAfterOrderByStartsAt(clock.instant()).stream()
                .map(AppointmentResponse::of).toList();
    }

    Notice noticeFor(long appointmentId) {
        Appointment appointment = appointments.findById(appointmentId).orElseThrow(ApiException::notFound);
        Client client = appointment.getClient();
        Language language = client.getPreferredLanguage();
        String day = texts.day(appointment.getStartsAt(), language);
        String time = texts.time(appointment.getStartsAt());
        boolean lost = appointment.getStatus() == CANCELLED || (appointment.getStatus() == CONFIRMED
                && !workingTime.takesPlace(clock.instant()).test(appointment));
        if (!lost) {
            return new Notice(client, texts.text("notice.moved", language, day, time), List.of());
        }
        List<Slot> offers = offersInsteadOf(appointment);
        if (offers.isEmpty()) {
            return new Notice(client, texts.text("notice.lost-without-offer", language, day, time), offers);
        }
        String offered = offers.stream().map(slot -> texts.text("notice.offer", language,
                        texts.day(slot.startsAt(), language), texts.time(slot.startsAt()),
                        slot.staff().getFullName()))
                .collect(Collectors.joining("; "));
        return new Notice(client, texts.text("notice.lost", language, day, time, offered), offers);
    }

    /**
     * One slot on each of the next days that have any, from the day of the appointment on: as close as possible
     * to the time of day the client had chosen, and with the same person where that makes no difference.
     */
    private List<Slot> offersInsteadOf(Appointment appointment) {
        Instant now = clock.instant();
        LocalDate today = ClinicTime.dayOf(now);
        LocalDate day = ClinicTime.dayOf(appointment.getStartsAt());
        // After a cancellation the old slot looks free, but the clinic had its reason, so that day is left out.
        LocalDate wanted = appointment.getStatus() == CANCELLED ? day.plusDays(1) : day;
        LocalDate from = wanted.isBefore(today) ? today : wanted;
        // A second treatment on one day needs a doctor's approval, so such days are not offered.
        Set<LocalDate> taken = appointments.findAllByClientIdAndStatusInAndStartsAtAfterOrderByStartsAt(
                        appointment.getClient().getId(), BLOCKING, ClinicTime.startOf(from)).stream()
                .filter(other -> !other.getId().equals(appointment.getId()))
                .map(other -> ClinicTime.dayOf(other.getStartsAt())).collect(Collectors.toSet());
        LocalTime time = timeOf(appointment.getStartsAt());
        Comparator<Slot> best = Comparator
                .comparing((Slot slot) -> Duration.between(time, timeOf(slot.startsAt())).abs())
                .thenComparing(slot -> !slot.staff().getId().equals(appointment.getStaff().getId()));
        Map<LocalDate, List<Slot>> byDay = availability
                .freeSlots(appointment.getTreatment().getId(), new DateRange(from, from.plusDays(DAYS_AHEAD)),
                        appointment.getId()).stream()
                .filter(slot -> !slot.startsAt().isBefore(now.plus(minimumNotice)))
                .collect(Collectors.groupingBy(slot -> ClinicTime.dayOf(slot.startsAt()), TreeMap::new,
                        Collectors.toList()));
        return byDay.entrySet().stream().filter(free -> !taken.contains(free.getKey())).limit(OFFERS)
                .map(free -> free.getValue().stream().min(best).orElseThrow()).toList();
    }

    private static LocalTime timeOf(Instant instant) {
        return instant.atZone(ClinicTime.ZONE).toLocalTime();
    }
}
