package rs.elan.app.staff;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import rs.elan.app.IntegrationTest;

@ActiveProfiles("dev")
class FirstAdminSetupTest extends IntegrationTest {

    @Autowired
    private ApplicationContext context;

    @Autowired
    private StaffRepository repository;

    @Autowired
    private StaffService service;

    @Test
    void nothingElseAddsDataWhenTheAppStarts() {
        assertThat(context.getBeansOfType(ApplicationRunner.class).values())
                .filteredOn(runner -> runner.getClass().getPackageName().startsWith("rs.elan"))
                .hasOnlyElementsOfType(FirstAdminSetup.class);
    }

    @Test
    void anEmptyDatabaseGetsOneAdministratorWhoCanSignIn() {
        start("vlasnik", PASSWORD);

        assertThat(login("vlasnik", PASSWORD, new MockHttpSession())).hasStatusOk().bodyJson()
                .extractingPath("roles").asArray().containsExactly("ADMIN");
    }

    @Test
    void laterStartsChangeNothing() {
        insertStaff("postojeci", "RECEPTION");

        start("vlasnik", PASSWORD);

        assertThat(repository.count()).isOne();
    }

    @Test
    void withoutANameNobodyIsCreated() {
        start("", "");

        assertThat(repository.count()).isZero();
    }

    private void start(String username, String password) {
        new FirstAdminSetup(repository, service, new MockEnvironment()
                .withProperty("ELAN_FIRST_ADMIN_USERNAME", username)
                .withProperty("ELAN_FIRST_ADMIN_PASSWORD", password)).run(null);
    }
}
