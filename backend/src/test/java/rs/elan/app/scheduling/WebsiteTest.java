package rs.elan.app.scheduling;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** The home page after the opening. */
@TestPropertySource(properties = "elan.booking-open=true")
class WebsiteTest extends SchedulingTest {

    /** Every test comes from its own address, because the limits count per address. */
    private static int addresses;

    private String address;

    @BeforeEach
    void newVisitor() {
        address = "10.0.1." + ++addresses;
    }

    @Test
    void showsActiveTreatmentsWithoutSigningIn() {
        jdbc.sql("UPDATE treatment SET active = false WHERE id = ?").param(laser).update();

        assertThat(visit("")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"bookingOpen": true, "treatments": [{"name": "Konsultacija", "durationMin": 30}]}""");
        assertThat(visit("")).bodyJson().extractingPath("$.treatments.length()").isEqualTo(1);
    }

    @Test
    void aBookedSlotIsConfirmedAndNoLongerOffered() {
        assertThat(body(slots())).contains(at("10:00").toString());

        assertThat(book(consultation, "10:00", "060 555 0401")).hasStatus(201).bodyJson().isLenientlyEqualTo("""
                {"treatmentName": "Konsultacija", "staffName": "Test doktor", "startsAt": "%s"}""".formatted(at("10:00")));

        assertThat(jdbc.sql("SELECT status || ' ' || source FROM appointment WHERE created_by IS NULL")
                .query(String.class).single()).isEqualTo("CONFIRMED WEB");
        assertThat(body(slots())).doesNotContain(at("10:00").toString());
        assertThat(jdbc.sql("SELECT count(*) FROM audit_log WHERE entity_type = 'APPOINTMENT' AND actor_id IS NULL")
                .query(Long.class).single()).isEqualTo(2);
    }

    @Test
    void aTakenSlotIsRefusedAndLeavesNoClientBehind() {
        confirmed(ana, consultation, doctor, "10:00");
        long before = clients();

        MvcTestResult refused = book(consultation, "10:00", "060 555 0402");

        assertThat(refused).hasStatus(409);
        assertThat(code(refused)).isEqualTo("slot-taken");
        assertThat(clients()).isEqualTo(before);
    }

    @Test
    void aNewClientStartsWithTheConsultation() {
        jdbc.sql("UPDATE treatment SET requires_prior_consultation = true WHERE id = ?").param(laser).update();

        assertThat(code(book(laser, "10:00", "060 555 0403"))).isEqualTo("consultation-required");
    }

    @Test
    void aKnownPhoneNumberIsLeftToTheReception() {
        book(consultation, "10:00", "060 555 0404");

        assertThat(code(book(consultation, "11:00", "+381 60 555 0404"))).isEqualTo("reception-only");
    }

    @Test
    void wrongDetailsAreExplainedAndTooManyBookingsRefused() {
        assertThat(book(consultation, "10:00", "nemam")).hasStatus(400).bodyJson()
                .extractingPath("errors[0].field").isEqualTo("phone");
        for (int i = 0; i < 10; i++) {
            book(consultation, "08:00", "060 555 0405");
        }
        assertThat(book(consultation, "10:00", "060 555 0405")).hasStatus(429);
    }

    private MvcTestResult slots() {
        return visit("/slots?treatmentId=%d&from=%s&to=%s".formatted(consultation, MONDAY, MONDAY));
    }

    private MvcTestResult visit(String path) {
        return mvc.get().uri("/api/public/website" + path).exchange();
    }

    private MvcTestResult book(long treatment, String time, String phone) {
        return mvc.post().uri("/api/public/website/bookings").contentType(MediaType.APPLICATION_JSON).content("""
                        {"treatmentId": %d, "staffId": %d, "startsAt": "%s", "firstName": "Vera", "lastName": "Test",
                         "phone": "%s", "language": "sr"}""".formatted(treatment, doctor, at(time), phone))
                .with(request -> {
                    request.setRemoteAddr(address);
                    return request;
                }).exchange();
    }

    private long clients() {
        return jdbc.sql("SELECT count(*) FROM client").query(Long.class).single();
    }
}
