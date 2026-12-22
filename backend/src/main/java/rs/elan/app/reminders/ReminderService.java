package rs.elan.app.reminders;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;
import rs.elan.app.clients.Client;
import rs.elan.app.clients.Language;
import rs.elan.app.common.ApiException;
import rs.elan.app.common.ClinicTime;
import rs.elan.app.integrations.NotDeliveredException;
import rs.elan.app.integrations.ReminderChannel;
import rs.elan.app.reminders.Reminder.Kind;
import rs.elan.app.reminders.Reminder.Status;
import rs.elan.app.scheduling.Appointment;
import rs.elan.app.staff.Role;
import rs.elan.app.tasks.AutomaticTasks;

/**
 * Reminds clients who agreed to it. Being reminded twice is worse than a phone call from the reception, so
 * whenever it is not certain that a message was refused, nothing more is sent and the reception gets a task.
 */
@Service
class ReminderService {

    private static final Logger log = LoggerFactory.getLogger(ReminderService.class);

    private static final int MAX_ATTEMPTS = 3;
    private static final Duration RETRY_AFTER = Duration.ofMinutes(5);
    /** Longer than sending through all channels can take. */
    private static final Duration INTERRUPTED_AFTER = Duration.ofMinutes(15);

    private final ReminderRepository repository;
    private final List<ReminderChannel> channels;
    private final AutomaticTasks tasks;
    private final MessageSource texts;
    private final TransactionOperations transactions;
    private final Clock clock;

    ReminderService(ReminderRepository repository, List<ReminderChannel> channels, AutomaticTasks tasks,
            MessageSource texts, TransactionOperations transactions, Clock clock) {
        this.repository = repository;
        this.channels = channels.stream().sorted(Comparator.comparing(ReminderChannel::type)).toList();
        this.tasks = tasks;
        this.texts = texts;
        this.transactions = transactions;
        this.clock = clock;
    }

    void sendDue() {
        Instant now = clock.instant();
        for (Reminder interrupted : repository.findAllByStatusAndLastAttemptAtBefore(Status.SENDING,
                now.minus(INTERRUPTED_AFTER))) {
            finish(interrupted.getId(), null, true);
        }
        for (Kind kind : Kind.values()) {
            List<Appointment> due = repository.findDue(kind, now.plus(kind.lastChance), now.plus(kind.ahead),
                    now.minus(RETRY_AFTER));
            for (Appointment appointment : due) {
                if (kind == Kind.FIRST_VISIT && repository.hasVisitBefore(appointment.getClient().getId(),
                        appointment.getStartsAt())) {
                    continue;
                }
                try {
                    remind(appointment, kind);
                } catch (RuntimeException e) {
                    // One client's problem must not keep the others from being reminded.
                    log.error("Reminder {} for appointment {} failed: {}", kind, appointment.getId(),
                            e.getClass().getName());
                }
            }
        }
    }

    private void remind(Appointment appointment, Kind kind) {
        Instant now = clock.instant();
        Long id = transactions.execute(status -> repository.claim(appointment.getId(), kind.name(),
                appointment.getStartsAt(), now, now.minus(RETRY_AFTER)) == 0 ? null
                : repository.findByAppointmentIdAndKindAndStartsAt(appointment.getId(), kind,
                        appointment.getStartsAt()).orElseThrow().getId());
        if (id == null) {
            return;
        }
        ReminderChannel.Type sentBy = null;
        boolean uncertain = false;
        try {
            sentBy = send(appointment, kind);
        } catch (RuntimeException e) {
            // Without the message, which could quote the client's number or address.
            log.warn("Nobody knows whether reminder {} was delivered: {}", id, e.getClass().getName());
            uncertain = true;
        }
        finish(id, sentBy, uncertain);
    }

    /** Returns the channel that took the message, or null when all of them refused. */
    private ReminderChannel.Type send(Appointment appointment, Kind kind) {
        Client client = appointment.getClient();
        Language language = client.getPreferredLanguage();
        String subject = text("reminder.subject", language);
        String text = textOf(appointment, kind, language);
        for (ReminderChannel channel : channels) {
            String address = channel.type() == ReminderChannel.Type.EMAIL ? client.getEmail() : client.getPhone();
            if (address == null) {
                continue;
            }
            try {
                channel.send(address, subject, text);
                return channel.type();
            } catch (NotDeliveredException e) {
                log.info("{} did not take the reminder for appointment {}", channel.type(), appointment.getId());
            }
        }
        return null;
    }

    private void finish(long id, ReminderChannel.Type sentBy, boolean uncertain) {
        transactions.executeWithoutResult(status -> {
            Reminder reminder = repository.findById(id).orElseThrow();
            Instant lastChance = reminder.getStartsAt().minus(reminder.getKind().lastChance);
            if (sentBy != null) {
                reminder.sentBy(sentBy);
            } else if (!uncertain && reminder.getAttempts() < MAX_ATTEMPTS
                    && clock.instant().plus(RETRY_AFTER).isBefore(lastChance)) {
                reminder.tryAgain();
            } else {
                reminder.giveUp();
                askReceptionToCall(reminder.getAppointmentId());
            }
        });
    }

    private void askReceptionToCall(long appointmentId) {
        Appointment appointment = repository.findAppointment(appointmentId).orElseThrow();
        String note = texts.getMessage("task.reminder-failed.note", new Object[] {
                appointment.getClient().getFullName(), day(appointment, Language.sr), time(appointment)}, Locale.ROOT);
        tasks.add(Role.RECEPTION, texts.getMessage("task.reminder-failed.title", null, Locale.ROOT), note,
                ClinicTime.dayOf(clock.instant()));
    }

    /** Says nothing about the treatment: others may see the client's phone. */
    private String textOf(Appointment appointment, Kind kind, Language language) {
        return text(kind == Kind.DAY_BEFORE ? "reminder.day-before" : "reminder.first-visit", language,
                day(appointment, language), time(appointment));
    }

    private String day(Appointment appointment, Language language) {
        Locale locale = language == Language.sr ? Locale.forLanguageTag("sr-Latn") : Locale.of(language.name());
        return local(appointment).format(DateTimeFormatter.ofPattern(text("reminder.day-format", language), locale));
    }

    private static String time(Appointment appointment) {
        return local(appointment).format(DateTimeFormatter.ofPattern("HH:mm"));
    }

    private static ZonedDateTime local(Appointment appointment) {
        return appointment.getStartsAt().atZone(ClinicTime.ZONE);
    }

    private String text(String key, Language language, Object... values) {
        return texts.getMessage(key, values, Locale.of(language.name()));
    }

    record Overview(Client client, List<Reminder> reminders) {
    }

    /** The reminders for the time the appointment has now. */
    Overview of(long appointmentId) {
        Appointment appointment = repository.findAppointment(appointmentId).orElseThrow(ApiException::notFound);
        return new Overview(appointment.getClient(), repository.findForCurrentTime(appointmentId));
    }
}
