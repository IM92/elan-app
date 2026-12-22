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

    enum Channel { WEB, INSTAGRAM, WHATSAPP, SMS }

    /** Who answers the visitor. */
    enum Handler { BOT, RECEPTION, DOCTOR }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    private Channel channel;

    /** Only in the website chat. */
    private String tokenHash;

    /** The phone number, or on Instagram the id of the account; null in the website chat. */
    private String contactId;

    private String contactName;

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

    /** A new chat on the website. */
    Conversation(String tokenHash, Language language, Instant now) {
        this.channel = Channel.WEB;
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

    void isWith(String contactName) {
        this.contactName = contactName;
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

    void nobodyWaits() {
        waitingSince = null;
    }

    /** Ends the part of a doctor or, in the website chat, of any person. The chatbot works only there. */
    void release() {
        handler = channel == Channel.WEB ? Handler.BOT : Handler.RECEPTION;
        waitingSince = null;
    }

    /** It turned out not to be medical. Whoever is waiting still is. */
    void backToReception() {
        handler = Handler.RECEPTION;
    }

    Long getId() {
        return id;
    }

    Channel getChannel() {
        return channel;
    }

    String getContactId() {
        return contactId;
    }

    String getContactName() {
        return contactName;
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
