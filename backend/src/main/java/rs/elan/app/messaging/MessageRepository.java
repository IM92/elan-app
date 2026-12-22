package rs.elan.app.messaging;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import rs.elan.app.messaging.Message.Direction;

interface MessageRepository extends JpaRepository<Message, Long> {

    @EntityGraph(attributePaths = "approvedBy")
    List<Message> findAllByConversationIdAndIdGreaterThanOrderById(long conversationId, long afterId);

    @Query("SELECT m FROM Message m WHERE m.id IN "
            + "(SELECT max(l.id) FROM Message l WHERE l.conversationId IN :conversationIds GROUP BY l.conversationId)")
    List<Message> findLatestOf(Collection<Long> conversationIds);

    long countByDirectionAndSentAtAfter(Direction direction, Instant after);
}
