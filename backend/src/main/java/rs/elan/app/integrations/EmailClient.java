package rs.elan.app.integrations;

public interface EmailClient {

    /**
     * Sends a plain text email.
     *
     * @throws NotDeliveredException when it was not accepted
     */
    void send(String address, String subject, String text);
}
