package rs.elan.app.messaging;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.time.Instant;
import rs.elan.app.integrations.ChatAssistant.Category;
import rs.elan.app.staff.Staff;

@Entity
class Message {

    enum Direction { IN, OUT }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long conversationId;

    @Enumerated(EnumType.STRING)
    private Direction direction;

    private String body;

    @Enumerated(EnumType.STRING)
    private Category category;

    @JoinColumn(name = "approved_by")
    @ManyToOne(fetch = FetchType.LAZY)
    private Staff approvedBy;

    private Instant sentAt;

    /** The id in the other app; null in the website chat and for our own messages. */
    private String externalId;

    /** A photo came with it, which we do not keep. */
    private boolean photo;

    /** On a client's message a suggested answer; on ours the suggestion it was made from. Null without the AI. */
    private String aiDraft;

    protected Message() {
    }

    static Message incoming(long conversationId, String body, Instant now) {
        return new Message(conversationId, Direction.IN, body, null, now);
    }

    /** From Instagram, WhatsApp or SMS. The text is empty when only a photo was sent. */
    static Message incoming(long conversationId, String body, boolean photo, String externalId, Instant now) {
        Message message = incoming(conversationId, body, now);
        message.photo = photo;
        message.externalId = externalId;
        return message;
    }

    /** From the chatbot or a fixed text. */
    static Message automatic(long conversationId, String body, Instant now) {
        return new Message(conversationId, Direction.OUT, body, null, now);
    }

    static Message fromStaff(long conversationId, String body, Staff author, Instant now) {
        return new Message(conversationId, Direction.OUT, body, author, now);
    }

    private Message(long conversationId, Direction direction, String body, Staff approvedBy, Instant sentAt) {
        this.conversationId = conversationId;
        this.direction = direction;
        this.body = body;
        this.approvedBy = approvedBy;
        this.sentAt = sentAt;
    }

    void assess(Category category) {
        this.category = category;
        if (category == Category.MEDICAL) {
            aiDraft = null;
        }
    }

    void suggest(String draft) {
        aiDraft = draft;
    }

    /** Moves the suggestion from the client's message to this answer. */
    void madeFromDraftOf(Message question) {
        aiDraft = question.aiDraft;
        question.aiDraft = null;
    }

    String getAiDraft() {
        return aiDraft;
    }

    Long getId() {
        return id;
    }

    Long getConversationId() {
        return conversationId;
    }

    Direction getDirection() {
        return direction;
    }

    String getBody() {
        return body;
    }

    boolean hasPhoto() {
        return photo;
    }

    Category getCategory() {
        return category;
    }

    Staff getApprovedBy() {
        return approvedBy;
    }

    Instant getSentAt() {
        return sentAt;
    }
}
