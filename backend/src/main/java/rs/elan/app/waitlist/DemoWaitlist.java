package rs.elan.app.waitlist;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import rs.elan.app.clients.Language;

/** Invented people who wait for an appointment, for local development. */
@Component
@Profile("demo")
class DemoWaitlist implements ApplicationRunner {

    private final WaitlistRepository repository;
    private final WaitlistService service;

    DemoWaitlist(WaitlistRepository repository, WaitlistService service) {
        this.repository = repository;
        this.service = service;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (repository.count() > 0) {
            return;
        }
        service.addFromWebsite(new WaitlistEntry.Details("Sanja", "Izmišljena", "+381605550111", null, Language.sr,
                "Medicinsko čišćenje lica, popodne"));
        service.addFromWebsite(new WaitlistEntry.Details("Oliver", "Example", "+381605550112", "oliver@example.com",
                Language.en, "Consultation, any day before 11"));
    }
}
