package rs.elan.app.integrations;

public interface InstagramClient {

    /**
     * Sends a text to an Instagram account that has written to the clinic before.
     *
     * @throws NotDeliveredException when it was not accepted
     */
    void send(String recipientId, String text);
}
