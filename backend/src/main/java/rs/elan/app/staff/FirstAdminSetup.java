package rs.elan.app.staff;

import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Creates the first administrator on an empty database, from ELAN_FIRST_ADMIN_USERNAME and
 * ELAN_FIRST_ADMIN_PASSWORD. Does nothing once any staff member exists.
 */
@Component
class FirstAdminSetup implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(FirstAdminSetup.class);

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
        if (repository.count() > 0) {
            return;
        }
        String username = environment.getProperty("ELAN_FIRST_ADMIN_USERNAME");
        if (!StringUtils.hasText(username)) {
            log.warn("Nobody can sign in yet: set ELAN_FIRST_ADMIN_USERNAME and ELAN_FIRST_ADMIN_PASSWORD");
            return;
        }
        service.create(username, "Administrator", "ÉLAN", Set.of(Role.ADMIN),
                environment.getRequiredProperty("ELAN_FIRST_ADMIN_PASSWORD"));
    }
}
