package rs.elan.app.reminders;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnBooleanProperty("elan.reminders.enabled")
class ReminderJob {

    private final ReminderService service;

    ReminderJob(ReminderService service) {
        this.service = service;
    }

    @Scheduled(initialDelayString = "${elan.reminders.interval}", fixedDelayString = "${elan.reminders.interval}")
    void sendDue() {
        service.sendDue();
    }
}
