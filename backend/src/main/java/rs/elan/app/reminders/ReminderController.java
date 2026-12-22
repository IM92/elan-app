package rs.elan.app.reminders;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import rs.elan.app.integrations.ReminderChannel;

/** Shows the reception whether a client was reminded, and if not, why. */
@RestController
class ReminderController {

    record ReminderResponse(Reminder.Kind kind, Reminder.Status status,
            @Schema(types = {"string", "null"}) ReminderChannel.Type channel, Instant lastAttemptAt) {
    }

    record AppointmentRemindersResponse(
            @Schema(description = "False while the clinic sends no reminders at all") boolean enabled,
            boolean consent,
            @Schema(description = "Whether there is a phone number or an email address") boolean reachable,
            List<ReminderResponse> reminders) {
    }

    private final ReminderService service;
    private final boolean enabled;

    ReminderController(ReminderService service, @Value("${elan.reminders.enabled}") boolean enabled) {
        this.service = service;
        this.enabled = enabled;
    }

    @GetMapping("/api/appointments/{id}/reminders")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPTION')")
    AppointmentRemindersResponse reminders(@PathVariable long id) {
        ReminderService.Overview found = service.of(id);
        return new AppointmentRemindersResponse(enabled, found.client().getReminderConsentAt() != null,
                found.client().getPhone() != null || found.client().getEmail() != null,
                found.reminders().stream().map(r -> new ReminderResponse(r.getKind(), r.getStatus(), r.getChannel(),
                        r.getLastAttemptAt())).toList());
    }
}
