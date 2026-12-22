package rs.elan.app.scheduling;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** The demo before the opening: the waitlist comes first, but the calendar can be tried out. */
@TestPropertySource(properties = "elan.booking-preview=true")
class WebsitePreviewTest extends SchedulingTest {

    @Test
    void theCalendarWorksAlthoughTheClinicIsNotOpen() {
        assertThat(mvc.get().uri("/api/public/website")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"bookingOpen": false, "bookingPreview": true}""");
        assertThat(mvc.get().uri("/api/public/website/slots?treatmentId=%d&from=%s&to=%s"
                .formatted(consultation, MONDAY, MONDAY))).hasStatusOk().bodyJson()
                .extractingPath("[0].staffId").isEqualTo((int) doctor);
    }
}
