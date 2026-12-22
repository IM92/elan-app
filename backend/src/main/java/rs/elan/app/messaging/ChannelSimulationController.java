package rs.elan.app.messaging;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import rs.elan.app.clients.ClientService;
import rs.elan.app.common.ApiException;
import rs.elan.app.messaging.Conversation.Channel;

/** Lets staff write as if they were a client on Instagram, WhatsApp or SMS. Only there in tests. */
@RestController
@RequestMapping("/api/channel-simulation")
@ConditionalOnBooleanProperty("elan.channels.simulated")
@PreAuthorize("hasAnyRole('ADMIN', 'RECEPTION', 'DOCTOR')")
class ChannelSimulationController {

    record SimulatedMessageRequest(
            @NotNull(message = "{validation.required}") Channel channel,
            @Schema(description = "The account on Instagram, otherwise a phone number")
            @NotBlank(message = "{validation.required}")
            @Size(max = 100, message = "{validation.too-long}") String sender,
            @Size(max = 1000, message = "{validation.too-long}") String text,
            boolean photo) {
    }

    private final ChannelService service;

    ChannelSimulationController(ChannelService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void simulateMessage(@Valid @RequestBody SimulatedMessageRequest request) {
        String text = request.text() == null ? "" : request.text().strip();
        if (request.channel() == Channel.WEB || text.isEmpty() && !request.photo()) {
            throw ApiException.invalidField(request.channel() == Channel.WEB ? "channel" : "text",
                    "validation.required");
        }
        String name = request.sender().strip();
        String id = "simulated-" + name.toLowerCase(Locale.ROOT);
        if (request.channel() != Channel.INSTAGRAM) {
            try {
                name = ClientService.normalizePhone(name);
            } catch (ApiException e) {
                throw ApiException.invalidField("sender", "validation.phone");
            }
            id = name;
        }
        service.receive(new ChannelService.Incoming(request.channel(), id, name,
                UUID.randomUUID().toString(), text, request.photo()));
    }
}
