package rs.elan.app.messaging;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;
import rs.elan.app.clients.Client;
import rs.elan.app.clients.ClientService;
import rs.elan.app.common.ApiException;
import rs.elan.app.common.ClinicTime;
import rs.elan.app.integrations.ChatAssistant;
import rs.elan.app.scheduling.AppointmentSource;
import rs.elan.app.scheduling.ClientBooking;
import rs.elan.app.scheduling.ClientBooking.FreeSlot;
import rs.elan.app.scheduling.ClientBooking.OwnAppointment;

/**
 * What the chatbot can do, limited to the client of one conversation. The rules are enforced behind
 * {@link ClientBooking}, so nothing the AI says or is talked into can get around them.
 */
@Component
class ChatTools {

    private static final int MAX_DAYS = 7;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE yyyy-MM-dd", Locale.ENGLISH);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final ClientBooking booking;
    private final ClientService clients;
    private final ConversationRepository conversations;
    private final TransactionOperations transactions;
    private final Clock clock;

    ChatTools(ClientBooking booking, ClientService clients, ConversationRepository conversations,
            TransactionOperations transactions, Clock clock) {
        this.booking = booking;
        this.clients = clients;
        this.conversations = conversations;
        this.transactions = transactions;
        this.clock = clock;
    }

    String treatments() {
        return booking.treatments().stream()
                .map(t -> "- id %d: %s, %d minutes%s%s".formatted(t.id(), t.name(), t.durationMin(),
                        t.consultation() ? ", this is the consultation" : "",
                        t.requiresPriorConsultation() ? ", requires a consultation" : ""))
                .collect(Collectors.joining("\n"));
    }

    @Transactional(readOnly = true)
    public String situation(long conversationId) {
        Client client = conversations.findById(conversationId).orElseThrow().getClient();
        String now = "It is now %s in the clinic.".formatted(at(clock.instant()));
        if (client == null) {
            return now + " The visitor has no appointments made in this chat.";
        }
        List<OwnAppointment> upcoming = booking.upcoming(client.getId());
        return now + " The visitor is " + client.getFullName() + ". "
                + (client.getReminderConsentAt() == null ? "They have not agreed to reminders. "
                        : "They have agreed to reminders. ")
                + (upcoming.isEmpty() ? "They have no upcoming appointments."
                        : "Their upcoming appointments:\n" + upcoming.stream().map(ChatTools::describe)
                                .collect(Collectors.joining("\n")));
    }

    /** For suggested replies. Does not name the client, whom the AI does not need to know. */
    @Transactional(readOnly = true)
    public String situationForDraft(long conversationId) {
        Client client = conversations.findById(conversationId).orElseThrow().getClient();
        List<OwnAppointment> upcoming = client == null ? List.of() : booking.upcoming(client.getId());
        return "It is now %s in the clinic. ".formatted(at(clock.instant()))
                + (client == null ? "It is not known who the client is."
                        : upcoming.isEmpty() ? "The client has no upcoming appointments."
                        : "The client's upcoming appointments:\n" + upcoming.stream().map(ChatTools::describe)
                                .collect(Collectors.joining("\n")));
    }

    String freeSlots(long treatmentId, LocalDate from, LocalDate to) {
        return attempt(() -> {
            LocalDate last = to.isAfter(from.plusDays(MAX_DAYS - 1)) ? from.plusDays(MAX_DAYS - 1) : to;
            List<FreeSlot> slots = booking.freeSlots(treatmentId, from, last);
            if (!slots.isEmpty()) {
                return list(slots);
            }
            return booking.freeSlots(treatmentId, from, from.plusDays(30)).stream().findFirst()
                    .map(slot -> "Nothing is free then. The first free slot after that is "
                            + at(slot.startsAt()) + ", " + person(slot) + ".")
                    .orElse("Nothing is free in the 30 days from " + from + ".");
        });
    }

    /** {@code callReception} is run when the assistant asks for a person, {@code booked} after each confirmed appointment. */
    ChatAssistant.Tools forConversation(long conversationId, Runnable callReception, Runnable booked) {
        return new ChatAssistant.Tools() {

            @Override
            public String findFreeSlots(long treatmentId, LocalDate from, LocalDate to) {
                return freeSlots(treatmentId, from, to);
            }

            @Override
            public String holdSlot(String firstName, String lastName, String phone, long treatmentId, long staffId,
                    LocalDateTime startsAt) {
                return attempt(() -> transactions.execute(status -> {
                    Conversation conversation = conversations.lock(conversationId).orElseThrow();
                    if (conversation.getClient() == null) {
                        booking.requireFreeForNewClient(treatmentId, staffId, instant(startsAt));
                        var client = clients.register(firstName, lastName, phone, conversation.getLanguage(),
                                false);
                        if (client.isEmpty()) {
                            return "Not done: only the reception can book this. Call the reception.";
                        }
                        conversation.belongsTo(client.get());
                    }
                    return "Held for 10 minutes, not booked yet: " + describe(booking.hold(
                            conversation.getClient().getId(), treatmentId, staffId, instant(startsAt),
                            AppointmentSource.WEB));
                }));
            }

            @Override
            public String confirmAppointment(long appointmentId) {
                return attempt(() -> {
                    OwnAppointment appointment = booking.confirm(clientId(), appointmentId);
                    booked.run();
                    return "Booked: " + describe(appointment);
                });
            }

            @Override
            public String moveAppointment(long appointmentId, long staffId, LocalDateTime startsAt) {
                return attempt(() -> "Moved: "
                        + describe(booking.move(clientId(), appointmentId, staffId, instant(startsAt))));
            }

            @Override
            public String cancelAppointment(long appointmentId) {
                return attempt(() -> {
                    booking.cancel(clientId(), appointmentId);
                    return "Cancelled.";
                });
            }

            @Override
            public String setReminders(boolean wanted) {
                return attempt(() -> {
                    clients.setReminderConsent(clientId(), wanted);
                    return wanted ? "Saved: the visitor agrees to reminders."
                            : "Saved: the visitor gets no reminders.";
                });
            }

            @Override
            public String callReception() {
                callReception.run();
                return "The reception has been notified and takes over this conversation.";
            }

            private long clientId() {
                return transactions.execute(status -> {
                    Client client = conversations.findById(conversationId).orElseThrow().getClient();
                    if (client == null) {
                        throw ApiException.notFound();
                    }
                    return client.getId();
                });
            }
        };
    }

    private static String attempt(Supplier<String> action) {
        try {
            return action.get();
        } catch (ApiException e) {
            return "Not done: " + explain(e.code());
        } catch (DataIntegrityViolationException | ConcurrencyFailureException e) {
            // Someone else was faster; the database had the last word.
            return "Not done: " + explain("slot-taken");
        }
    }

    private static String explain(String code) {
        return switch (code) {
            case "slot-taken", "slot-in-past" -> "this slot is not free. Look up free slots again.";
            case "short-notice" -> "this slot starts too soon to be booked here. Offer a later one, or call the "
                    + "reception.";
            case "hold-expired" -> "the 10 minutes are over. Look up free slots and hold one again.";
            case "consultation-required" -> "this treatment requires a completed consultation. Offer a consultation.";
            case "same-day-approval-required" -> "the visitor already has an appointment that day, and a second one "
                    + "needs a doctor's approval. Offer another day, or call the reception.";
            case "too-many-appointments" -> "the visitor has the most appointments this chat may book. Call the "
                    + "reception for more.";
            case "appointment-status" -> "the appointment can no longer be changed here. Call the reception.";
            case "not-found" -> "there is no such treatment or appointment for this visitor.";
            case "phone" -> "this is not a valid phone number. Ask for it again.";
            default -> "the details are not valid (" + code + ").";
        };
    }

    /** For example "Monday 2027-01-04, Test Doktor (staffId 2): 09:00, 09:15". */
    private static String list(List<FreeSlot> slots) {
        return slots.stream().collect(Collectors.groupingBy(
                        slot -> DAY.format(slot.startsAt().atZone(ClinicTime.ZONE)) + ", " + person(slot),
                        LinkedHashMap::new,
                        Collectors.mapping(slot -> TIME.format(slot.startsAt().atZone(ClinicTime.ZONE)),
                                Collectors.joining(", "))))
                .entrySet().stream().map(day -> day.getKey() + ": " + day.getValue())
                .collect(Collectors.joining("\n"));
    }

    private static String person(FreeSlot slot) {
        return slot.staffName() + " (staffId " + slot.staffId() + ")";
    }

    private static String describe(OwnAppointment a) {
        return "appointmentId %d: %s, %s, with %s, %s".formatted(a.id(), a.treatmentName(), at(a.startsAt()),
                a.staffName(), a.confirmed() ? "booked" : "held, not confirmed");
    }

    private static String at(Instant instant) {
        return DAY.format(instant.atZone(ClinicTime.ZONE)) + " at " + TIME.format(instant.atZone(ClinicTime.ZONE));
    }

    private static Instant instant(LocalDateTime clinicTime) {
        return clinicTime.atZone(ClinicTime.ZONE).toInstant();
    }
}
