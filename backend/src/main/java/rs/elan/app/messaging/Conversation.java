package rs.elan.app.messaging;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Version;
import java.time.Instant;
import rs.elan.app.clients.Client;
import rs.elan.app.clients.Language;

@Entity
class Conversation {

    enum Channel { WEB }

    /** Who answers the visitor. */
    enum Handler { BOT, RECEPTION, DOCTOR }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    private Channel channel;

    private String tokenHash;

    @Enumerated(EnumType.STRING)
    private Language language;

    @ManyToOne(fetch = FetchType.LAZY)
    private Client client;

    @Enumerated(EnumType.STRING)
    private Handler handler;

    private Instant waitingSince;

    private Instant createdAt;

    private Instant lastMessageAt;

    @Version
    private long version;

    protected Conversation() {
    }

    Conversation(Channel channel, String tokenHash, Language language, Instant now) {
        this.channel = channel;
        this.tokenHash = tokenHash;
        this.language = language;
        this.handler = Handler.BOT;
        this.createdAt = now;
        this.lastMessageAt = now;
    }

    void messageAt(Instant now) {
        lastMessageAt = now;
    }

    void speaks(Language language) {
        this.language = language;
    }

    void belongsTo(Client client) {
        this.client = client;
    }

    /** From here on a person answers. A conversation that is with a doctor never goes back to the reception. */
    void handOver(Handler to, Instant now) {
        if (handler != Handler.DOCTOR) {
            handler = to;
        }
        waitForStaff(now);
    }

    void waitForStaff(Instant now) {
        if (waitingSince == null) {
            waitingSince = now;
        }
    }

    void answeredByStaff() {
        waitingSince = null;
    }

    void returnToBot() {
        handler = Handler.BOT;
        waitingSince = null;
    }

    Long getId() {
        return id;
    }

    Channel getChannel() {
        return channel;
    }

    Language getLanguage() {
        return language;
    }

    Client getClient() {
        return client;
    }

    Handler getHandler() {
        return handler;
    }

    Instant getWaitingSince() {
        return waitingSince;
    }

    Instant getLastMessageAt() {
        return lastMessageAt;
    }
}
