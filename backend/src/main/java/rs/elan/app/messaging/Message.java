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

    protected Message() {
    }

    static Message incoming(long conversationId, String body, Instant now) {
        return new Message(conversationId, Direction.IN, body, null, now);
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
