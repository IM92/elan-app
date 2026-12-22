package rs.elan.app.messaging;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import rs.elan.app.integrations.ChatAssistant.Category;
import rs.elan.app.messaging.Message.Direction;

interface MessageRepository extends JpaRepository<Message, Long> {

    @EntityGraph(attributePaths = "approvedBy")
    List<Message> findAllByConversationIdAndIdGreaterThanOrderById(long conversationId, long afterId);

    @Query("SELECT m FROM Message m WHERE m.id IN "
            + "(SELECT max(l.id) FROM Message l WHERE l.conversationId IN :conversationIds GROUP BY l.conversationId)")
    List<Message> findLatestOf(Collection<Long> conversationIds);

    /** Messages from visitors of the website chat, the only ones that reach the AI. */
    @Query("SELECT count(m) FROM Message m JOIN Conversation c ON c.id = m.conversationId "
            + "WHERE c.channel = 'WEB' AND m.direction = 'IN' AND m.sentAt > :after")
    long countInChatSince(Instant after);

    boolean existsByConversationIdAndExternalId(long conversationId, String externalId);

    boolean existsByConversationIdAndCategory(long conversationId, Category category);

    Optional<Message> findByIdAndConversationId(long id, long conversationId);

    Optional<Message> findFirstByConversationIdAndDirectionOrderByIdDesc(long conversationId, Direction direction);
}
