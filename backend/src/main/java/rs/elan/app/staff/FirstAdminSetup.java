package rs.elan.app.staff;

import java.util.Set;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Creates the first administrator on an empty database, from ELAN_FIRST_ADMIN_USERNAME and
 * ELAN_FIRST_ADMIN_PASSWORD. Does nothing once any staff member exists.
 */
@Component
@ConditionalOnProperty("ELAN_FIRST_ADMIN_USERNAME")
class FirstAdminSetup implements ApplicationRunner {

    private final StaffRepository repository;
    private final StaffService service;
    private final Environment environment;

    FirstAdminSetup(StaffRepository repository, StaffService service, Environment environment) {
        this.repository = repository;
        this.service = service;
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (repository.count() == 0) {
            service.create(environment.getRequiredProperty("ELAN_FIRST_ADMIN_USERNAME"), "Administrator", "ÉLAN",
                    Set.of(Role.ADMIN), environment.getRequiredProperty("ELAN_FIRST_ADMIN_PASSWORD"));
        }
    }
}
