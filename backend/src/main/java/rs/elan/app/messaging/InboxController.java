package rs.elan.app.messaging;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import rs.elan.app.common.StaffPrincipal;
import rs.elan.app.integrations.ChatAssistant.Category;

@RestController
@RequestMapping("/api/conversations")
@PreAuthorize("hasAnyRole('ADMIN', 'RECEPTION', 'DOCTOR')")
class InboxController {

    private static final int PREVIEW_LENGTH = 40;

    record ConversationResponse(long id, Conversation.Channel channel, Conversation.Handler handler,
            @Schema(types = {"integer", "null"}) Long clientId,
            @Schema(types = {"string", "null"}) String clientName,
            @Schema(types = {"string", "null"}, description = "Null when nobody has to answer") Instant waitingSince,
            Instant lastMessageAt, String preview) {
    }

    record MessageResponse(long id, Message.Direction direction, String body,
            @Schema(description = "True when only the beginning is shown, because the message is for the doctor")
            boolean shortened,
            @Schema(types = {"string", "null"}) Category category,
            @Schema(types = {"string", "null"}, description = "Null for the visitor and the chatbot")
            String staffName,
            Instant sentAt) {
    }

    record ReplyRequest(@NotBlank(message = "{validation.required}")
            @Size(max = 2000, message = "{validation.too-long}") String text) {
    }

    private final InboxService service;

    InboxController(InboxService service) {
        this.service = service;
    }

    @GetMapping
    List<ConversationResponse> list() {
        return service.list().stream().map(entry -> {
            Conversation c = entry.conversation();
            return new ConversationResponse(c.getId(), c.getChannel(), c.getHandler(),
                    c.getClient() == null ? null : c.getClient().getId(),
                    c.getClient() == null ? null : c.getClient().getFullName(),
                    c.getWaitingSince(), c.getLastMessageAt(), preview(entry.latest().getBody()));
        }).toList();
    }

    @GetMapping("/{id}/messages")
    List<MessageResponse> messages(@PathVariable long id, HttpServletRequest http) {
        boolean doctor = isDoctor(http);
        List<Message> messages = service.messages(id);
        return messages.stream().map(message -> {
            boolean shortened = !doctor && message.getCategory() == Category.MEDICAL && message.getBody().length() > PREVIEW_LENGTH;
            return new MessageResponse(message.getId(), message.getDirection(),
                    shortened ? preview(message.getBody()) : message.getBody(), shortened, message.getCategory(),
                    message.getApprovedBy() == null ? null : message.getApprovedBy().getFullName(),
                    message.getSentAt());
        }).toList();
    }

    @PostMapping("/{id}/messages")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reply(@PathVariable long id, @Valid @RequestBody ReplyRequest request,
            @AuthenticationPrincipal StaffPrincipal principal, HttpServletRequest http) {
        service.reply(id, request.text().strip(), principal.id(), isDoctor(http));
    }

    @PostMapping("/{id}/return-to-bot")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void returnToBot(@PathVariable long id, HttpServletRequest http) {
        service.returnToBot(id, isDoctor(http));
    }

    private static boolean isDoctor(HttpServletRequest http) {
        return http.isUserInRole("DOCTOR");
    }

    private static String preview(String body) {
        return body.length() <= PREVIEW_LENGTH ? body : body.substring(0, PREVIEW_LENGTH).strip() + "…";
    }
}
