package rs.elan.app;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class HealthTest extends IntegrationTest {

    @Test
    void anybodyLearnsOnlyWhetherTheAppWorks() {
        assertThat(mvc.get().uri("/actuator/health").exchange()).hasStatusOk().bodyJson()
                .isStrictlyEqualTo("{\"status\": \"UP\"}");
    }

    @Test
    void nothingElseAboutTheServerIsShown() {
        for (String endpoint : new String[] {"env", "metrics", "loggers", "heapdump"}) {
            assertThat(mvc.get().uri("/actuator/" + endpoint).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
        }
    }
}
