package rs.elan.app.scheduling;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** The clinic is open, but no SMS service is connected: a visitor is told so, and the code never leaks. */
@TestPropertySource(properties = {"elan.booking-open=true", "elan.channels.simulated=false"})
class WebsiteWithoutSmsTest extends SchedulingTest {

    @Test
    void noCodeCanBeSent() {
        MvcTestResult refused = mvc.post().uri("/api/public/website/codes").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"treatmentId": %d, "staffId": %d, "startsAt": "%s", "phone": "060 555 0430",
                         "language": "sr"}""".formatted(consultation, doctor, at("10:00"))).exchange();

        assertThat(refused).hasStatus(502);
        assertThat(code(refused)).isEqualTo("code-not-sent");
        assertThat(body(refused)).doesNotContain("trialCode");
    }
}
