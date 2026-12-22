package rs.elan.app.scheduling;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import rs.elan.app.common.ClinicTime;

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
    void treatmentsHaveNamesInOtherLanguages() {
        jdbc.sql("UPDATE treatment SET name_uk = 'Консультація' WHERE id = ?").param(consultation).update();

        assertThat(visit("")).bodyJson().extractingPath("$.treatments[?(@.name == 'Konsultacija')].nameUk").asArray()
                .containsExactly("Консультація");
        assertThat(visit("")).bodyJson().extractingPath("$.treatments[?(@.name == 'Konsultacija')].nameEn").asArray()
                .containsExactly((Object) null);
    }

    @ParameterizedTest
    @CsvSource({"sr, Unesite ispravan broj telefona", "en-GB, Enter a valid phone number", "ru, Введите правильный номер",
            "uk, Введіть правильний номер", "de, Unesite ispravan broj telefona"})
    void visitorsReadProblemsInTheirLanguage(String language, String expected) {
        assertThat(mvc.post().uri("/api/public/website/codes").contentType(MediaType.APPLICATION_JSON)
                .header("Accept-Language", language).content("""
                        {"treatmentId": %d, "staffId": %d, "startsAt": "%s", "phone": "nemam", "language": "sr"}"""
                        .formatted(consultation, doctor, at("10:00")))).hasStatus(400).bodyJson()
                .extractingPath("errors[0].message").asString().startsWith(expected);
    }

    @Test
    void validationIsTranslatedForVisitorsButNotForStaff() {
        assertThat(mvc.post().uri("/api/public/website/codes").contentType(MediaType.APPLICATION_JSON)
                .header("Accept-Language", "uk").content("{}")).hasStatus(400).bodyJson()
                .extractingPath("errors[0].message").isEqualTo("Обов’язкове поле.");
        assertThat(mvc.get().uri("/api/clients/999999").session(reception).header("Accept-Language", "en"))
                .hasStatus(404).bodyJson().extractingPath("detail").isEqualTo("Traženi podatak ne postoji.");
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
    void aTakenSlotDoesNotRevealWhoIsAClient() {
        book(consultation, "10:00", "060 555 0410");

        assertThat(code(book(consultation, "10:00", "060 555 0410"))).isEqualTo("slot-taken");
        assertThat(code(book(consultation, "10:00", "060 555 0411"))).isEqualTo("slot-taken");
    }

    @Test
    void theSameNumberSentSeveralTimesAtOnceBooksOnce() throws Exception {
        List<Callable<MvcTestResult>> attempts = List.of("09:00", "10:00", "11:00").stream()
                .map(time -> (Callable<MvcTestResult>) () -> book(consultation, time, "060 555 0412")).toList();
        try (var executor = Executors.newFixedThreadPool(attempts.size())) {
            executor.invokeAll(attempts);
        }

        assertThat(jdbc.sql("SELECT count(*) FROM client WHERE phone = '+381605550412'").query(Long.class).single())
                .isEqualTo(1);
        assertThat(jdbc.sql("SELECT count(*) FROM appointment").query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void withoutTheRightCodeNothingIsBooked() {
        MvcTestResult sent = askForCode(consultation, at("10:00"), "060 555 0420");
        String id = JsonPath.read(body(sent), "$.verificationId");
        String right = JsonPath.read(body(sent), "$.trialCode");
        String wrong = right.equals("000000") ? "000001" : "000000";

        assertThat(code(confirm(consultation, at("10:00"), "060 555 0421", id, right, ""))).isEqualTo("code-expired");
        for (int i = 0; i < 5; i++) {
            assertThat(confirm(consultation, at("10:00"), "060 555 0420", id, wrong, "")).hasStatus(400).bodyJson()
                    .extractingPath("errors[0].field").isEqualTo("code");
        }
        // Too many guesses: now even the right one is refused.
        assertThat(code(confirm(consultation, at("10:00"), "060 555 0420", id, right, ""))).isEqualTo("code-expired");
        assertThat(jdbc.sql("SELECT count(*) FROM appointment").query(Long.class).single()).isZero();
    }

    @Test
    void oneCodeBooksOnceButSurvivesATakenSlot() {
        MvcTestResult sent = askForCode(consultation, at("10:00"), "060 555 0422");
        String id = JsonPath.read(body(sent), "$.verificationId");
        String right = JsonPath.read(body(sent), "$.trialCode");
        confirmed(ana, consultation, doctor, "10:00");

        assertThat(code(confirm(consultation, at("10:00"), "060 555 0422", id, right, ""))).isEqualTo("slot-taken");
        assertThat(confirm(consultation, at("11:00"), "060 555 0422", id, right, "")).hasStatus(201);
        assertThat(code(confirm(consultation, at("09:00"), "060 555 0422", id, right, ""))).isEqualTo("code-expired");
    }

    @Test
    void askingForACodeDoesNotRevealWhoIsAClientAndIsLimitedPerNumber() {
        book(consultation, "09:00", "060 555 0423");

        assertThat(askForCode(consultation, at("10:00"), "060 555 0423")).hasStatusOk();
        assertThat(askForCode(consultation, at("10:00"), "060 555 0424")).hasStatusOk();
        assertThat(askForCode(consultation, at("10:00"), "060 555 0423")).hasStatusOk();
        assertThat(askForCode(consultation, at("10:00"), "060 555 0423")).hasStatus(429);
    }

    @Test
    void nothingIsOfferedOrBookedLessThanTwoHoursAhead() {
        jdbc.sql("DELETE FROM working_hours").update();
        jdbc.sql("""
                INSERT INTO working_hours (staff_id, day_of_week, starts_at, ends_at)
                SELECT ?, day, '00:00', '23:45' FROM unnest(ARRAY['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY',
                    'FRIDAY', 'SATURDAY', 'SUNDAY']) AS day""").param(doctor).update();
        LocalDate today = LocalDate.now(ClinicTime.ZONE);
        Instant earliest = Instant.now().plus(Duration.ofHours(2));

        List<String> offered = JsonPath.read(body(visit("/slots?treatmentId=%d&from=%s&to=%s"
                .formatted(consultation, today, today.plusDays(1)))), "$[*].startsAt");

        assertThat(offered).isNotEmpty().allSatisfy(start -> assertThat(Instant.parse(start)).isAfter(earliest));
        assertThat(code(book(consultation, Instant.now().plus(Duration.ofHours(1)), "060 555 0413", "")))
                .isEqualTo("short-notice");
    }

    @Test
    void theReceptionSeesWhatIsNewUntilSomebodyNoticesIt() {
        book(consultation, "10:00", "060 555 0414");
        confirmed(ana, consultation, doctor, "11:00");

        MvcTestResult unseen = get("/api/appointments/unseen", reception);
        assertThat(unseen).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                [{"clientName": "Vera Test", "unseen": true}]""");
        long id = ((Number) JsonPath.read(body(unseen), "$[0].id")).longValue();

        assertThat(action(id, "seen")).hasStatusOk().bodyJson().extractingPath("unseen").isEqualTo(false);

        assertThat(get("/api/appointments/unseen", reception)).bodyJson().isStrictlyEqualTo("[]");
        assertThat(jdbc.sql("SELECT count(*) FROM audit_log WHERE entity_type = 'APPOINTMENT' AND actor_id IS NOT NULL"
                + " AND entity_id = ?").param(id).query(Long.class).single()).isEqualTo(1);
        assertThat(get("/api/appointments/unseen", loggedIn("doktor"))).hasStatus(403);
    }

    @Test
    void remindersNeedTheVisitorsOwnYes() {
        book(consultation, "10:00", "060 555 0406");
        assertThat(clientsWithReminders()).isZero();

        assertThat(book(consultation, "11:00", "060 555 0407", ", \"reminderConsent\": true")).hasStatus(201);
        assertThat(clientsWithReminders()).isEqualTo(1);
        assertThat(jdbc.sql("SELECT count(*) FROM client WHERE marketing_consent_at IS NOT NULL").query(Long.class)
                .single()).isZero();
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

    private long clientsWithReminders() {
        return jdbc.sql("SELECT count(*) FROM client WHERE reminder_consent_at IS NOT NULL").query(Long.class)
                .single();
    }

    private MvcTestResult book(long treatment, String time, String phone) {
        return book(treatment, time, phone, "");
    }

    private MvcTestResult book(long treatment, String time, String phone, String more) {
        return book(treatment, at(time), phone, more);
    }

    /** Both steps, as the page does them. When no code is sent, the answer says why. */
    private MvcTestResult book(long treatment, Instant startsAt, String phone, String more) {
        MvcTestResult sent = askForCode(treatment, startsAt, phone);
        if (sent.getResponse().getStatus() != 200) {
            return sent;
        }
        return confirm(treatment, startsAt, phone, JsonPath.read(body(sent), "$.verificationId"),
                JsonPath.read(body(sent), "$.trialCode"), more);
    }

    private MvcTestResult askForCode(long treatment, Instant startsAt, String phone) {
        return post("/codes", """
                {"treatmentId": %d, "staffId": %d, "startsAt": "%s", "phone": "%s", "language": "sr"}"""
                .formatted(treatment, doctor, startsAt, phone));
    }

    private MvcTestResult confirm(long treatment, Instant startsAt, String phone, String verificationId, String code,
            String more) {
        return post("/bookings", """
                {"treatmentId": %d, "staffId": %d, "startsAt": "%s", "firstName": "Vera", "lastName": "Test",
                 "phone": "%s", "language": "sr", "verificationId": "%s", "code": "%s"%s}"""
                .formatted(treatment, doctor, startsAt, phone, verificationId, code, more));
    }

    private MvcTestResult post(String path, String json) {
        return mvc.post().uri("/api/public/website" + path).contentType(MediaType.APPLICATION_JSON).content(json)
                .with(request -> {
                    request.setRemoteAddr(address);
                    return request;
                }).exchange();
    }

    private long clients() {
        return jdbc.sql("SELECT count(*) FROM client").query(Long.class).single();
    }
}
