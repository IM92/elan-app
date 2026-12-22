package rs.elan.app.messaging;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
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
            @Schema(types = {"string", "null"}, description = "The name in the other app, or the phone number") String contactName,
            @Schema(types = {"string", "null"}, description = "Null when nobody has to answer") Instant waitingSince,
            Instant lastMessageAt,
            @Schema(description = "Empty when the last message is only a photo") String preview) {
    }

    record MessageResponse(long id, Message.Direction direction, String body,
            @Schema(description = "True when only the beginning is shown, because the message is for the doctor")
            boolean shortened,
            @Schema(description = "A photo was sent, which can only be seen in the original app") boolean photo,
            @Schema(types = {"string", "null"}) Category category,
            @Schema(types = {"string", "null"}, description = "Null for the visitor and the chatbot")
            String staffName,
            @Schema(description = "One of our answers that began as a suggestion from the AI") boolean aiDrafted,
            Instant sentAt) {
    }

    record ReplyRequest(@NotBlank(message = "{validation.required}")
            @Size(max = 2000, message = "{validation.too-long}") String text,
            @Schema(types = {"integer", "null"}, description = "The client's message whose suggested answer this is")
            Long draftMessageId) {
    }

    record DraftResponse(long messageId, String text) {
    }

    record CategoryRequest(@NotNull(message = "{validation.required}") Category category) {
    }

    record ConversationClientRequest(@NotNull(message = "{validation.required}") Long clientId) {
    }

    record InboxSettingsResponse(@Schema(description = "Instagram, WhatsApp and SMS are only simulated") boolean simulated,
            @Schema(description = "The AI can suggest answers") boolean drafts) {
    }

    private final InboxService service;
    private final DraftService drafts;
    private final boolean simulated;

    InboxController(InboxService service, DraftService drafts,
            @Value("${elan.channels.simulated}") boolean simulated) {
        this.service = service;
        this.drafts = drafts;
        this.simulated = simulated;
    }

    @GetMapping
    List<ConversationResponse> list() {
        return service.list().stream().map(entry -> {
            Conversation c = entry.conversation();
            return new ConversationResponse(c.getId(), c.getChannel(), c.getHandler(),
                    c.getClient() == null ? null : c.getClient().getId(),
                    c.getClient() == null ? null : c.getClient().getFullName(),
                    c.getContactName(), c.getWaitingSince(), c.getLastMessageAt(), preview(entry.latest().getBody()));
        }).toList();
    }

    @GetMapping("/{id}/messages")
    List<MessageResponse> messages(@PathVariable long id, HttpServletRequest http) {
        boolean doctor = isDoctor(http);
        List<Message> messages = service.messages(id);
        return messages.stream().map(message -> {
            boolean shortened = !doctor && message.getCategory() == Category.MEDICAL && message.getBody().length() > PREVIEW_LENGTH;
            return new MessageResponse(message.getId(), message.getDirection(),
                    shortened ? preview(message.getBody()) : message.getBody(), shortened, message.hasPhoto(),
                    message.getCategory(),
                    message.getApprovedBy() == null ? null : message.getApprovedBy().getFullName(),
                    message.getDirection() == Message.Direction.OUT && message.getAiDraft() != null,
                    message.getSentAt());
        }).toList();
    }

    @PostMapping("/{id}/messages")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reply(@PathVariable long id, @Valid @RequestBody ReplyRequest request,
            @AuthenticationPrincipal StaffPrincipal principal, HttpServletRequest http) {
        service.reply(id, request.text().strip(), request.draftMessageId(), principal.id(), isDoctor(http));
    }

    /** Suggests an answer. It is sent only when somebody posts it as a message. */
    @PostMapping("/{id}/draft")
    DraftResponse suggestReply(@PathVariable long id) {
        DraftService.Draft draft = drafts.draft(id);
        return new DraftResponse(draft.messageId(), draft.text());
    }

    @PostMapping("/{id}/release")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void release(@PathVariable long id, HttpServletRequest http) {
        service.release(id, isDoctor(http));
    }

    @PostMapping("/{id}/no-answer-needed")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void needsNoAnswer(@PathVariable long id, HttpServletRequest http) {
        service.needsNoAnswer(id, isDoctor(http));
    }

    @PutMapping("/{id}/messages/{messageId}/category")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void correctCategory(@PathVariable long id, @PathVariable long messageId,
            @Valid @RequestBody CategoryRequest request, HttpServletRequest http) {
        service.correctCategory(id, messageId, request.category(), isDoctor(http));
    }

    @PutMapping("/{id}/client")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPTION')")
    void connectConversation(@PathVariable long id, @Valid @RequestBody ConversationClientRequest request) {
        service.connectClient(id, request.clientId());
    }

    @GetMapping("/settings")
    InboxSettingsResponse inboxSettings() {
        return new InboxSettingsResponse(simulated, drafts.isEnabled());
    }

    private static boolean isDoctor(HttpServletRequest http) {
        return http.isUserInRole("DOCTOR");
    }

    private static String preview(String body) {
        return body.length() <= PREVIEW_LENGTH ? body : body.substring(0, PREVIEW_LENGTH).strip() + "…";
    }
}
