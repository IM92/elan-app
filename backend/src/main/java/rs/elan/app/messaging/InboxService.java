package rs.elan.app.messaging;

import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rs.elan.app.audit.AuditLog.Action;
import rs.elan.app.audit.AuditLog.EntityType;
import rs.elan.app.audit.AuditService;
import rs.elan.app.audit.Change;
import rs.elan.app.clients.ClientService;
import rs.elan.app.common.ApiException;
import rs.elan.app.integrations.ChatAssistant.Category;
import rs.elan.app.integrations.NotDeliveredException;
import rs.elan.app.messaging.Conversation.Channel;
import rs.elan.app.messaging.Conversation.Handler;
import rs.elan.app.messaging.Message.Direction;
import rs.elan.app.staff.StaffDirectory;

/** The staff's side of all conversations. What is with a doctor can only be answered or released by a doctor. */
@Service
@Transactional
class InboxService {

    /** How long after the client's last message these apps let a person answer freely. */
    private static final Map<Channel, Duration> REPLY_WINDOWS =
            Map.of(Channel.INSTAGRAM, Duration.ofDays(7), Channel.WHATSAPP, Duration.ofHours(24));

    /** The AI marks what it does not know, such as a price, for a person to fill in. */
    private static final Pattern GAP = Pattern.compile("\\[[^\\]]*]");

    record Entry(Conversation conversation, Message latest) {
    }

    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final ChannelService channels;
    private final ClientService clients;
    private final StaffDirectory staff;
    private final AuditService audit;
    private final Clock clock;

    InboxService(ConversationRepository conversations, MessageRepository messages, ChannelService channels,
            ClientService clients, StaffDirectory staff, AuditService audit, Clock clock) {
        this.conversations = conversations;
        this.messages = messages;
        this.channels = channels;
        this.clients = clients;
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

    /**
     * The person who writes also takes the conversation over from the chatbot. Sending comes last: when the
     * other app refuses the message, nothing is saved.
     *
     * @param draftMessageId the client's message whose suggested answer this is, changed or not; null when a person
     *         wrote it alone
     */
    void reply(long conversationId, String body, Long draftMessageId, long staffId, boolean doctor) {
        Conversation conversation = lock(conversationId, doctor);
        checkReplyWindow(conversation);
        if (conversation.getHandler() == Handler.BOT) {
            conversation.handOver(Handler.RECEPTION, clock.instant());
        }
        conversation.nobodyWaits();
        conversation.messageAt(clock.instant());
        Message message = messages.save(Message.fromStaff(conversationId, body, staff.get(staffId), clock.instant()));
        if (conversation.getHandler() == Handler.DOCTOR) {
            // The answer is about the visitor's health as well, so it is protected in the same way.
            message.assess(Category.MEDICAL);
        }
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("conversationId", String.valueOf(conversationId));
        fields.put("approvedBy", String.valueOf(staffId));
        if (draftMessageId != null) {
            message.madeFromDraftOf(draftedMessage(conversation, draftMessageId, body));
            fields.put("aiDraft", message.getAiDraft().equals(body) ? "UNCHANGED" : "EDITED");
        }
        audit.record(Action.CREATED, EntityType.MESSAGE, message.getId(), Change.between(Map.of(), fields));
        messages.flush();
        try {
            channels.send(conversation, body);
        } catch (NotDeliveredException e) {
            throw ApiException.badGateway("error.not-delivered");
        }
    }

    private Message draftedMessage(Conversation conversation, long messageId, String body) {
        if (conversation.getHandler() == Handler.DOCTOR) {
            throw ApiException.conflict("error.no-draft");
        }
        if (GAP.matcher(body).find()) {
            throw ApiException.invalidField("text", "validation.draft-gaps");
        }
        return messages.findByIdAndConversationId(messageId, conversation.getId())
                .filter(message -> message.getDirection() == Direction.IN && message.getAiDraft() != null)
                .orElseThrow(() -> ApiException.conflict("error.draft-outdated"));
    }

    /** Gives a website chat back to the chatbot, and any other conversation from the doctor to the reception. */
    void release(long conversationId, boolean doctor) {
        lock(conversationId, doctor).release();
    }

    void needsNoAnswer(long conversationId, boolean doctor) {
        lock(conversationId, doctor).nobodyWaits();
    }

    /** Anyone may call a doctor to a message; only a doctor may say that it was not medical. */
    void correctCategory(long conversationId, long messageId, Category category, boolean doctor) {
        Conversation conversation = conversations.lock(conversationId).orElseThrow(ApiException::notFound);
        Message message = messages.findByIdAndConversationId(messageId, conversationId)
                .filter(found -> found.getDirection() == Direction.IN).orElseThrow(ApiException::notFound);
        Category before = message.getCategory();
        if (before == category) {
            return;
        }
        if (before == Category.MEDICAL && !doctor) {
            throw ApiException.forbidden();
        }
        message.assess(category);
        messages.flush();
        if (category == Category.MEDICAL) {
            conversation.handOver(Handler.DOCTOR, clock.instant());
        } else if (conversation.getHandler() == Handler.DOCTOR
                && !messages.existsByConversationIdAndCategory(conversationId, Category.MEDICAL)) {
            conversation.backToReception();
        }
        if (category == Category.SPAM && conversation.getHandler() != Handler.DOCTOR) {
            conversation.nobodyWaits();
        }
        audit.record(Action.UPDATED, EntityType.MESSAGE, messageId, Map.of("category",
                new Change(before == null ? null : before.name(), category.name())));
    }

    /**
     * Not for the website chat: there the chatbot shows and changes the appointments of whoever the
     * conversation belongs to, and nobody has checked who is typing.
     */
    void connectClient(long conversationId, long clientId) {
        Conversation conversation = conversations.lock(conversationId).orElseThrow(ApiException::notFound);
        if (conversation.getChannel() == Channel.WEB) {
            throw ApiException.forbidden();
        }
        conversation.belongsTo(clients.get(clientId));
    }

    private void checkReplyWindow(Conversation conversation) {
        Duration window = REPLY_WINDOWS.get(conversation.getChannel());
        if (window != null && messages
                .findFirstByConversationIdAndDirectionOrderByIdDesc(conversation.getId(), Direction.IN)
                .filter(last -> last.getSentAt().plus(window).isBefore(clock.instant())).isPresent()) {
            throw ApiException.conflict("error.reply-window");
        }
    }

    private Conversation lock(long id, boolean doctor) {
        Conversation conversation = conversations.lock(id).orElseThrow(ApiException::notFound);
        if (conversation.getHandler() == Handler.DOCTOR && !doctor) {
            throw ApiException.forbidden();
        }
        return conversation;
    }
}
