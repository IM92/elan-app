package rs.elan.app.integrations;

/** The other app did not take the message, so the client will not get it. */
public class NotDeliveredException extends RuntimeException {

    public NotDeliveredException(String reason) {
        super(reason);
    }
}
