package rs.elan.app.staff;

import java.util.Set;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** Invented people, only with the demo profile. All share the password in ELAN_DEMO_PASSWORD. */
@Component
@Profile("demo")
@Order(1)
class DemoStaff implements ApplicationRunner {

    private final StaffRepository repository;
    private final StaffService service;
    private final Environment environment;

    DemoStaff(StaffRepository repository, StaffService service, Environment environment) {
        this.repository = repository;
        this.service = service;
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (repository.count() > 0) {
            return;
        }
        String password = environment.getRequiredProperty("ELAN_DEMO_PASSWORD");
        service.create("vlasnica", "Demo", "Vlasnica", Set.of(Role.ADMIN, Role.DOCTOR), password);
        service.create("recepcija", "Demo", "Recepcija", Set.of(Role.RECEPTION), password);
        service.create("doktor", "Demo", "Doktor", Set.of(Role.DOCTOR), password);
        service.create("sestra", "Demo", "Sestra", Set.of(Role.NURSE), password);
    }
}
