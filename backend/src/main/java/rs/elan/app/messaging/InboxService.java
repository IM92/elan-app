package rs.elan.app.messaging;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rs.elan.app.audit.AuditLog.Action;
import rs.elan.app.audit.AuditLog.EntityType;
import rs.elan.app.audit.AuditService;
import rs.elan.app.audit.Change;
import rs.elan.app.common.ApiException;
import rs.elan.app.integrations.ChatAssistant.Category;
import rs.elan.app.messaging.Conversation.Handler;
import rs.elan.app.staff.StaffDirectory;

/** The staff's side of all conversations. What is with a doctor can only be answered or released by a doctor. */
@Service
@Transactional
class InboxService {

    record Entry(Conversation conversation, Message latest) {
    }

    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final StaffDirectory staff;
    private final AuditService audit;
    private final Clock clock;

    InboxService(ConversationRepository conversations, MessageRepository messages, StaffDirectory staff,
            AuditService audit, Clock clock) {
        this.conversations = conversations;
        this.messages = messages;
        this.staff = staff;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    List<Entry> list() {
        List<Conversation> found = conversations.findForInbox();
        Map<Long, Message> latest = messages.findLatestOf(found.stream().map(Conversation::getId).toList()).stream()
                .collect(Collectors.toMap(Message::getConversationId, Function.identity()));
        return found.stream().map(conversation -> new Entry(conversation, latest.get(conversation.getId()))).toList();
    }

    @Transactional(readOnly = true)
    List<Message> messages(long conversationId) {
        if (!conversations.existsById(conversationId)) {
            throw ApiException.notFound();
        }
        return messages.findAllByConversationIdAndIdGreaterThanOrderById(conversationId, 0);
    }

    /** The person who writes also takes the conversation over from the chatbot. */
    void reply(long conversationId, String body, long staffId, boolean doctor) {
        Conversation conversation = lock(conversationId, doctor);
        if (conversation.getHandler() == Handler.BOT) {
            conversation.handOver(Handler.RECEPTION, clock.instant());
        }
        conversation.answeredByStaff();
        conversation.messageAt(clock.instant());
        Message message = messages.save(Message.fromStaff(conversationId, body, staff.get(staffId), clock.instant()));
        if (conversation.getHandler() == Handler.DOCTOR) {
            // The answer is about the visitor's health as well, so it is protected in the same way.
            message.assess(Category.MEDICAL);
        }
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("conversationId", String.valueOf(conversationId));
        fields.put("approvedBy", String.valueOf(staffId));
        audit.record(Action.CREATED, EntityType.MESSAGE, message.getId(), Change.between(Map.of(), fields));
    }

    void returnToBot(long conversationId, boolean doctor) {
        lock(conversationId, doctor).returnToBot();
    }

    private Conversation lock(long id, boolean doctor) {
        Conversation conversation = conversations.lock(id).orElseThrow(ApiException::notFound);
        if (conversation.getHandler() == Handler.DOCTOR && !doctor) {
            throw ApiException.forbidden();
        }
        return conversation;
    }
}
