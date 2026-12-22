package rs.elan.app.integrations;

/** One way of reminding clients of their appointments. */
public interface ReminderChannel {

    /** In the order in which they are tried. */
    enum Type { WHATSAPP, SMS, EMAIL }

    Type type();

    /**
     * Sends a reminder.
     *
     * @param address an email address for EMAIL, otherwise a phone number in the international form
     * @param subject only used by email
     * @throws NotDeliveredException when it was certainly not accepted, so that the next channel may be tried
     */
    void send(String address, String subject, String text);
}
