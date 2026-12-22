package rs.elan.app.clients;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Invented clients for local development, one for each language. */
@Component
@Profile("demo")
@Order(3)
class DemoClients implements ApplicationRunner {

    private final ClientRepository repository;
    private final ClientService service;

    DemoClients(ClientRepository repository, ClientService service) {
        this.repository = repository;
        this.service = service;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (repository.count() > 0) {
            return;
        }
        service.create(new Client.Details("Milica", "Probna", "+381605550101", "milica.probna", null, Language.sr,
                true, true));
        service.create(new Client.Details("Emily", "Sample", "+381605550102", null, "emily@example.com", Language.en,
                true, false));
        service.create(new Client.Details("Daria", "Primerova", "+381605550103", "daria.primer", null, Language.ru,
                false, false));
    }
}
