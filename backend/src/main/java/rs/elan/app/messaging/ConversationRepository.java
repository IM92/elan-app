package rs.elan.app.messaging;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.jpa.repository.Query;

interface ConversationRepository extends JpaRepository<Conversation, Long> {

    Optional<Conversation> findByTokenHash(String tokenHash);

    /** For changes: the visitor, the chatbot and staff can all write at the same moment. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Conversation c WHERE c.id = :id")
    Optional<Conversation> lock(long id);

    /** Adds a conversation outside the website unless it is there already, also when two messages arrive at once. */
    @Modifying
    @NativeQuery("""
            INSERT INTO conversation (channel, contact_id, handler, created_at, last_message_at)
            VALUES (:channel, :contactId, 'RECEPTION', :now, :now)
            ON CONFLICT (channel, contact_id) DO NOTHING""")
    void addIfMissing(String channel, String contactId, Instant now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Conversation c WHERE c.channel = :channel AND c.contactId = :contactId")
    Conversation lockByContact(Conversation.Channel channel, String contactId);

    /** Whoever has waited longest comes first, then the most recent conversations. */
    @EntityGraph(attributePaths = "client")
    @Query("SELECT c FROM Conversation c ORDER BY c.waitingSince ASC NULLS LAST, c.lastMessageAt DESC LIMIT 100")
    List<Conversation> findForInbox();
}
