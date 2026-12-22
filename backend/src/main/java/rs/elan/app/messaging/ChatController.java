package rs.elan.app.messaging;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import rs.elan.app.clients.Language;
import rs.elan.app.common.RateLimiter;

/** Open to anyone on the internet, and only there at all when the chatbot is turned on. */
@RestController
@RequestMapping("/api/public/chat")
@ConditionalOnBooleanProperty("elan.chatbot.enabled")
class ChatController {

    /** In a header, because addresses end up in logs. */
    private static final String TOKEN = "X-Chat-Token";

    record StartChatRequest(@NotNull(message = "{validation.required}") Language language) {
    }

    record ChatStarted(String token) {
    }

    record ChatMessageRequest(@NotBlank(message = "{validation.required}")
            @Size(max = 1000, message = "{validation.too-long}") String text) {
    }

    /** Whether this message led to a confirmed appointment, which the home page counts. */
    record ChatAnswered(boolean booked) {
    }

    /** {@code fromStaff} is true for a person's answer, false for the chatbot. */
    record ChatMessage(long id, boolean fromVisitor, boolean fromStaff, String text, Instant sentAt) {

        static ChatMessage of(Message message) {
            return new ChatMessage(message.getId(), message.getDirection() == Message.Direction.IN,
                    message.getApprovedBy() != null, message.getBody(), message.getSentAt());
        }
    }

    private final ChatService service;
    private final RateLimiter starts;
    private final RateLimiter sends;

    ChatController(ChatService service, Clock clock) {
        this.service = service;
        this.starts = new RateLimiter(20, Duration.ofHours(1), clock);
        this.sends = new RateLimiter(20, Duration.ofMinutes(1), clock);
    }

    @PostMapping("/conversations")
    @ResponseStatus(HttpStatus.CREATED)
    ChatStarted start(@Valid @RequestBody StartChatRequest body, HttpServletRequest request) {
        starts.check(request.getRemoteAddr());
        return new ChatStarted(service.start(body.language()));
    }

    @GetMapping("/messages")
    List<ChatMessage> messages(@RequestHeader(TOKEN) String token, @RequestParam(defaultValue = "0") long after) {
        return service.messagesAfter(token, after).stream().map(ChatMessage::of).toList();
    }

    /** Answers once the chatbot has replied, which can take a while. The reply is among the messages. */
    @PostMapping("/messages")
    ChatAnswered send(@RequestHeader(TOKEN) String token, @Valid @RequestBody ChatMessageRequest body,
            HttpServletRequest request) {
        sends.check(request.getRemoteAddr());
        return new ChatAnswered(service.receive(token, body.text().strip()));
    }
}
