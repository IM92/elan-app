package rs.elan.app.messaging;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface ConversationRepository extends JpaRepository<Conversation, Long> {

    Optional<Conversation> findByTokenHash(String tokenHash);

    /** For changes: the visitor, the chatbot and staff can all write at the same moment. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Conversation c WHERE c.id = :id")
    Optional<Conversation> lock(long id);

    /** Whoever has waited longest comes first, then the most recent conversations. */
    @EntityGraph(attributePaths = "client")
    @Query("SELECT c FROM Conversation c ORDER BY c.waitingSince ASC NULLS LAST, c.lastMessageAt DESC LIMIT 100")
    List<Conversation> findForInbox();
}
