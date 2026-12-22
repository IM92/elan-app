package rs.elan.app.scheduling;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** The home page as it is by default: treatments are shown, but only the waitlist is open. */
class WebsiteBeforeOpeningTest extends SchedulingTest {

    @Test
    void nothingCanBeBookedYet() {
        assertThat(mvc.get().uri("/api/public/website")).hasStatusOk().bodyJson()
                .isLenientlyEqualTo("{\"bookingOpen\": false, \"bookingPreview\": false}");
        assertThat(mvc.get().uri("/api/public/website/slots?treatmentId=%d&from=%s&to=%s"
                .formatted(consultation, MONDAY, MONDAY))).hasStatus(404);
        assertThat(mvc.post().uri("/api/public/website/bookings").contentType(MediaType.APPLICATION_JSON).content("""
                {"treatmentId": %d, "staffId": %d, "startsAt": "%s", "firstName": "Vera", "lastName": "Test",
                 "phone": "060 555 0406", "language": "sr", "verificationId": "x", "code": "000000"}"""
                .formatted(consultation, doctor, at("10:00")))).hasStatus(404);
        assertThat(mvc.post().uri("/api/public/website/codes").contentType(MediaType.APPLICATION_JSON).content("""
                {"treatmentId": %d, "staffId": %d, "startsAt": "%s", "phone": "060 555 0406", "language": "sr"}"""
                .formatted(consultation, doctor, at("10:00")))).hasStatus(404);
        assertThat(jdbc.sql("SELECT count(*) FROM appointment").query(Long.class).single()).isZero();
    }
}
