package rs.elan.app.integrations;

public interface SmsClient {

    /**
     * Sends a text message.
     *
     * @param phone in the international form, such as +38160555010
     * @throws NotDeliveredException when it was not accepted
     */
    void send(String phone, String text);
}
