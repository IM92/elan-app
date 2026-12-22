package rs.elan.app.integrations;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import rs.elan.app.clients.Language;

/** The AI behind the website chat. It decides what to say; everything it does goes through {@link Tools}. */
public interface ChatAssistant {

    enum Category { GENERAL, BOOKING, MEDICAL, COMPLAINT, SPAM }

    /** One message of the conversation so far, oldest first. The last one is always the visitor's. */
    record Turn(boolean fromVisitor, String text) {
    }

    record Assessment(Category category, Language language) {
    }

    /**
     * @param treatments what can be booked, one per line
     * @param situation what holds right now: the time, and the visitor's own appointments
     */
    record Context(Language language, String treatments, String situation) {
    }

    /** Each method returns a text for the assistant to read, also when something was not possible. */
    interface Tools {

        String findFreeSlots(long treatmentId, LocalDate from, LocalDate to);

        /** Keeps a slot for 10 minutes. */
        String holdSlot(String firstName, String lastName, String phone, long treatmentId, long staffId,
                LocalDateTime startsAt);

        String confirmAppointment(long appointmentId);

        String moveAppointment(long appointmentId, long staffId, LocalDateTime startsAt);

        String cancelAppointment(long appointmentId);

        /** Records the visitor's own answer to whether they want reminders of their appointments. */
        String setReminders(boolean wanted);

        String callReception();
    }

    /** Thrown when no usable answer came back; a person then takes over. */
    class UnavailableException extends RuntimeException {

        public UnavailableException(String reason) {
            super(reason);
        }
    }

    Assessment assess(List<Turn> conversation);

    String reply(List<Turn> conversation, Context context, Tools tools);
}
