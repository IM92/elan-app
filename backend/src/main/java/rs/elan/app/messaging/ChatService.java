package rs.elan.app.messaging;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;
import rs.elan.app.clients.Language;
import rs.elan.app.common.ApiException;
import rs.elan.app.common.ClinicTime;
import rs.elan.app.integrations.ChatAssistant;
import rs.elan.app.integrations.ChatAssistant.Assessment;
import rs.elan.app.integrations.ChatAssistant.Category;
import rs.elan.app.integrations.ChatAssistant.Turn;
import rs.elan.app.messaging.Conversation.Handler;
import rs.elan.app.messaging.Message.Direction;

/**
 * The visitor's side of the website chat. Medical messages and complaints never reach the chatbot's
 * replies: they get a fixed text and go to a person. The AI is called outside of any transaction.
 */
@Service
class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);

    /** Enough for the AI to follow the conversation, and an upper limit on what one message costs. */
    private static final int HISTORY = 40;

    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final ChatAssistant assistant;
    private final ChatTools tools;
    private final MessageSource texts;
    private final TransactionOperations transactions;
    private final Clock clock;
    private final long maxMessagesPerDay;
    private final SecureRandom random = new SecureRandom();
    /** Conversations that are being answered right now; one message at a time each. */
    private final Set<Long> answering = ConcurrentHashMap.newKeySet();

    ChatService(ConversationRepository conversations, MessageRepository messages, ChatAssistant assistant,
            ChatTools tools, MessageSource texts, TransactionOperations transactions, Clock clock,
            @Value("${elan.chatbot.max-messages-per-day}") long maxMessagesPerDay) {
        this.conversations = conversations;
        this.messages = messages;
        this.assistant = assistant;
        this.tools = tools;
        this.texts = texts;
        this.transactions = transactions;
        this.clock = clock;
        this.maxMessagesPerDay = maxMessagesPerDay;
    }

    /** Returns the secret that gives access to the new conversation. */
    String start(Language language) {
        byte[] secret = new byte[32];
        random.nextBytes(secret);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
        transactions.executeWithoutResult(status -> {
            Conversation conversation = conversations.save(
                    new Conversation(hash(token), language, clock.instant()));
            messages.save(Message.automatic(conversation.getId(), text("chat.greeting", language), clock.instant()));
        });
        return token;
    }

    List<Message> messagesAfter(String token, long afterId) {
        return messages.findAllByConversationIdAndIdGreaterThanOrderById(find(token).getId(), afterId);
    }

    /** Saves the message and, unless a person has taken over, answers it. True when that booked an appointment. */
    boolean receive(String token, String body) {
        long id = find(token).getId();
        if (!answering.add(id)) {
            throw ApiException.conflict("error.chat-busy");
        }
        try {
            Message message = save(id, body);
            Handler handler = conversations.findById(id).orElseThrow().getHandler();
            // A doctor's conversation is not shown to the AI again, not even to be sorted.
            Assessment assessment = handler == Handler.DOCTOR ? new Assessment(Category.MEDICAL, null)
                    : assess(id, body);
            return record(id, message.getId(), assessment) && answer(id);
        } finally {
            answering.remove(id);
        }
    }

    private Message save(long id, String body) {
        return transactions.execute(status -> {
            conversations.lock(id).orElseThrow().messageAt(clock.instant());
            return messages.save(Message.incoming(id, body, clock.instant()));
        });
    }

    /** Null when it could not be found out. */
    private Assessment assess(long id, String body) {
        Language spoken = conversations.findById(id).orElseThrow().getLanguage();
        Optional<Language> medical = MedicalWords.languageOf(body, spoken);
        if (medical.isPresent()) {
            return new Assessment(Category.MEDICAL, medical.get());
        }
        if (messages.countInChatSince(ClinicTime.startOf(ClinicTime.dayOf(clock.instant()))) > maxMessagesPerDay) {
            log.warn("The chatbot has reached its daily limit; conversation {} goes to the reception", id);
            return null;
        }
        try {
            return assistant.assess(history(id));
        } catch (RuntimeException e) {
            logFailure(id, e);
            return null;
        }
    }

    /** Stores the assessment and hands over where a person is needed. True when the chatbot should answer. */
    private boolean record(long id, long messageId, Assessment assessment) {
        return transactions.execute(status -> {
            Conversation conversation = conversations.lock(id).orElseThrow();
            if (assessment != null) {
                messages.findById(messageId).orElseThrow().assess(assessment.category());
                if (assessment.language() != null) {
                    conversation.speaks(assessment.language());
                }
            }
            if (assessment != null && assessment.category() == Category.MEDICAL) {
                handOver(conversation, Handler.DOCTOR);
                return false;
            }
            if (assessment == null || assessment.category() == Category.COMPLAINT) {
                handOver(conversation, Handler.RECEPTION);
                return false;
            }
            if (conversation.getHandler() != Handler.BOT) {
                conversation.waitForStaff(clock.instant());
                return false;
            }
            return true;
        });
    }

    /** True when an appointment was confirmed on the way, even if the answer itself then failed. */
    private boolean answer(long id) {
        AtomicBoolean booked = new AtomicBoolean();
        try {
            Language language = conversations.findById(id).orElseThrow().getLanguage();
            String reply = assistant.reply(history(id),
                    new ChatAssistant.Context(language, tools.treatments(), tools.situation(id)),
                    tools.forConversation(id, () -> transactions.executeWithoutResult(status ->
                            conversations.lock(id).orElseThrow().handOver(Handler.RECEPTION, clock.instant())),
                            () -> booked.set(true)));
            transactions.executeWithoutResult(status -> {
                conversations.lock(id).orElseThrow().messageAt(clock.instant());
                messages.save(Message.automatic(id, reply, clock.instant()));
            });
        } catch (RuntimeException e) {
            logFailure(id, e);
            transactions.executeWithoutResult(status ->
                    handOver(conversations.lock(id).orElseThrow(), Handler.RECEPTION));
        }
        return booked.get();
    }

    /** Tells the visitor who will answer, but only when that changes. */
    private void handOver(Conversation conversation, Handler to) {
        Handler before = conversation.getHandler();
        conversation.handOver(to, clock.instant());
        if (conversation.getHandler() != before) {
            String key = conversation.getHandler() == Handler.DOCTOR ? "chat.doctor" : "chat.reception";
            messages.save(Message.automatic(conversation.getId(), text(key, conversation.getLanguage()),
                    clock.instant()));
        }
    }

    /**
     * What the AI may see. Exchanges with a doctor are left out, and so is the greeting, because a
     * conversation starts with the visitor.
     */
    private List<Turn> history(long id) {
        List<Message> all = messages.findAllByConversationIdAndIdGreaterThanOrderById(id, 0).stream()
                .filter(message -> message.getCategory() != Category.MEDICAL)
                .toList();
        return all.subList(Math.max(0, all.size() - HISTORY), all.size()).stream()
                .dropWhile(message -> message.getDirection() == Direction.OUT)
                .map(message -> new Turn(message.getDirection() == Direction.IN, message.getBody()))
                .toList();
    }

    private Conversation find(String token) {
        return conversations.findByTokenHash(hash(token)).orElseThrow(ApiException::notFound);
    }

    private String text(String key, Language language) {
        return texts.getMessage(key, null, Locale.of(language.name()));
    }

    /** Without the exception's message, which could quote the conversation. */
    private static void logFailure(long id, RuntimeException e) {
        log.warn("The chatbot could not answer conversation {}: {}", id,
                e instanceof ChatAssistant.UnavailableException ? e.getMessage() : e.getClass().getName());
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
