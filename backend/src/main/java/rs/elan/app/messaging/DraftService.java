package rs.elan.app.messaging;

import java.time.Clock;
import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;
import rs.elan.app.clients.Language;
import rs.elan.app.common.ApiException;
import rs.elan.app.common.RateLimiter;
import rs.elan.app.integrations.ChatAssistant;
import rs.elan.app.integrations.ChatAssistant.Assessment;
import rs.elan.app.integrations.ChatAssistant.Category;
import rs.elan.app.integrations.ChatAssistant.Turn;
import rs.elan.app.integrations.ReplyDraftService;
import rs.elan.app.messaging.Conversation.Handler;
import rs.elan.app.messaging.Message.Direction;

/**
 * Suggested answers, only when a staff member asks for one. Medical messages never reach the AI from here, and
 * nothing is sent: {@link InboxService#reply} does that once somebody has approved the text.
 */
@Service
class DraftService {

    private static final Logger log = LoggerFactory.getLogger(DraftService.class);

    /** Enough to follow the conversation, and an upper limit on what one suggestion costs. */
    private static final int HISTORY = 40;

    private static final Set<Category> ANSWERABLE =
            EnumSet.of(Category.GENERAL, Category.BOOKING, Category.COMPLAINT);

    /** @param messageId the client's message that it answers */
    record Draft(long messageId, String text) {
    }

    private record Question(long messageId, List<Turn> conversation, Language language) {
    }

    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final ChatAssistant assistant;
    private final ReplyDraftService drafts;
    private final ChatTools tools;
    private final TransactionOperations transactions;
    private final RateLimiter limiter;
    private final boolean enabled;

    DraftService(ConversationRepository conversations, MessageRepository messages, ChatAssistant assistant,
            ReplyDraftService drafts, ChatTools tools, TransactionOperations transactions, Clock clock,
            @Value("${elan.drafts.enabled}") boolean enabled, @Value("${elan.drafts.max-per-day}") int maxPerDay) {
        this.conversations = conversations;
        this.messages = messages;
        this.assistant = assistant;
        this.drafts = drafts;
        this.tools = tools;
        this.transactions = transactions;
        this.limiter = new RateLimiter(maxPerDay, Duration.ofDays(1), clock);
        this.enabled = enabled;
    }

    boolean isEnabled() {
        return enabled;
    }

    /** The AI is called outside of any transaction, so afterwards everything is checked again. */
    Draft draft(long conversationId) {
        if (!enabled) {
            throw ApiException.notFound();
        }
        Question question = transactions.execute(status -> question(conversationId));
        limiter.check("all");
        try {
            Assessment assessment = assistant.assess(question.conversation());
            if (assessment.category() == Category.MEDICAL) {
                giveToDoctor(conversationId, question.messageId());
                throw ApiException.conflict("error.draft-medical");
            }
            Language language = assessment.language() != null ? assessment.language()
                    : question.language() != null ? question.language() : Language.sr;
            String text = drafts.draft(question.conversation(), new ChatAssistant.Context(language, tools.treatments(),
                    tools.situationForDraft(conversationId)), tools::freeSlots);
            save(conversationId, question.messageId(), text);
            return new Draft(question.messageId(), text);
        } catch (ChatAssistant.UnavailableException e) {
            log.warn("No suggestion for conversation {}: {}", conversationId, e.getMessage());
            throw ApiException.badGateway("error.draft-unavailable");
        }
    }

    /** What to answer: the client's last message, unless somebody has answered it or it is not for the AI. */
    private Question question(long conversationId) {
        Conversation conversation = conversations.lock(conversationId).orElseThrow(ApiException::notFound);
        List<Message> all = messages.findAllByConversationIdAndIdGreaterThanOrderById(conversationId, 0);
        int last = all.size() - 1;
        // Fixed texts and the chatbot's words may follow the message, but no answer from staff.
        while (last >= 0 && all.get(last).getDirection() == Direction.OUT && all.get(last).getApprovedBy() == null) {
            last--;
        }
        if (conversation.getHandler() == Handler.DOCTOR || last < 0
                || all.get(last).getDirection() == Direction.OUT
                || !ANSWERABLE.contains(all.get(last).getCategory()) || all.get(last).getBody().isBlank()) {
            throw ApiException.conflict("error.no-draft");
        }
        // Whatever is medical or has not been sorted stays here.
        List<Message> shown = all.subList(0, last + 1).stream()
                .filter(message -> !message.getBody().isBlank() && (message.getDirection() == Direction.OUT
                        ? message.getCategory() != Category.MEDICAL
                        : message.getCategory() != null && message.getCategory() != Category.MEDICAL))
                .toList();
        List<Turn> turns = shown.subList(Math.max(0, shown.size() - HISTORY), shown.size()).stream()
                .dropWhile(message -> message.getDirection() == Direction.OUT)
                .map(message -> new Turn(message.getDirection() == Direction.IN, message.getBody()))
                .toList();
        return new Question(all.get(last).getId(), turns, conversation.getLanguage());
    }

    private void save(long conversationId, long messageId, String text) {
        transactions.executeWithoutResult(status -> {
            if (question(conversationId).messageId() != messageId) {
                throw ApiException.conflict("error.draft-outdated");
            }
            messages.findById(messageId).orElseThrow().suggest(text);
        });
    }

    private void giveToDoctor(long conversationId, long messageId) {
        transactions.executeWithoutResult(status -> {
            Conversation conversation = conversations.lock(conversationId).orElseThrow();
            messages.findById(messageId).orElseThrow().assess(Category.MEDICAL);
            conversation.handOver(Handler.DOCTOR, conversation.getLastMessageAt());
        });
    }
}
