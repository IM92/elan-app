package rs.elan.app.waitlist;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import rs.elan.app.integrations.CaptchaVerifier;
import rs.elan.app.scheduling.SchedulingTest;

@TestPropertySource(properties = "elan.website-origins=https://klinika.example")
class WaitlistTest extends SchedulingTest {

    private static final String SANJA = """
            {"firstName": " Sanja ", "lastName": "Test", "phone": "060 555 0301", "language": "%s",
             "interest": "Konsultacija", "contactConsent": %s}""";

    /** Every test writes from its own address, because the limit counts per address. */
    private static int addresses;

    @MockitoBean
    private CaptchaVerifier captcha;

    private String address;

    @BeforeEach
    void visitorIsHuman() {
        address = "10.0.0." + ++addresses;
        given(captcha.isHuman(any())).willReturn(true);
    }

    @ParameterizedTest
    @CsvSource({"sr, Hvala", "en, Thank you", "ru, Спасибо"})
    void theWebsiteFormAnswersInTheVisitorsLanguage(String language, String start) {
        assertThat(submit(SANJA.formatted(language, true))).hasStatus(201).bodyJson()
                .extractingPath("message").asString().startsWith(start);

        assertThat(get("/api/waitlist", reception)).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                [{"firstName": "Sanja", "phone": "+381605550301", "preferredLanguage": "%s", "source": "WEB",
                  "status": "NEW", "treatmentId": null, "clientId": null}]""".formatted(language));
        assertThat(jdbc.sql("SELECT count(*) FROM audit_log WHERE entity_type = 'WAITLIST_ENTRY' AND actor_id IS NULL")
                .query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void theFormIsRefusedWithoutConsentAPhoneOrACaptcha() {
        assertThat(submit(SANJA.formatted("sr", false))).hasStatus(400).bodyJson()
                .extractingPath("errors[0].field").isEqualTo("contactConsent");
        assertThat(submit(SANJA.formatted("sr", true).replace("060 555 0301", "nemam"))).hasStatus(400).bodyJson()
                .extractingPath("errors[0].field").isEqualTo("phone");
        given(captcha.isHuman(any())).willReturn(false);
        assertThat(submit(SANJA.formatted("sr", true))).hasStatus(400).bodyJson()
                .extractingPath("errors[0].field").isEqualTo("captchaToken");
        assertThat(entries()).isZero();
    }

    @Test
    void sendingTheFormTwiceCountsOnceAndTooOftenIsRefused() {
        for (int i = 0; i < 5; i++) {
            assertThat(submit(SANJA.formatted("sr", true))).hasStatus(201);
        }
        assertThat(entries()).isEqualTo(1);
        assertThat(submit(SANJA.formatted("sr", true))).hasStatus(429);
    }

    @Test
    void onlyTheClinicWebsiteMayPostFromAnotherOrigin() {
        assertThat(preflight("https://klinika.example")).hasStatusOk()
                .hasHeader("Access-Control-Allow-Origin", "https://klinika.example");
        assertThat(preflight("https://drugi.example")).hasStatus(403);
    }

    @Test
    void aCancelledSlotIsBookedForSomebodyWhoWaitsWithoutTypingTheirDetailsAgain() {
        long cancelled = confirmed(ana, consultation, doctor, "10:00");
        submit(SANJA.formatted("en", true));
        long entry = jdbc.sql("SELECT id FROM waitlist_entry").query(Long.class).single();
        action(cancelled, "cancel");

        MvcTestResult connected = post(entry, "client", "{}");
        assertThat(connected).hasStatusOk();
        long client = ((Number) JsonPath.read(body(connected), "$.clientId")).longValue();
        assertThat(get("/api/clients/" + client, reception)).bodyJson().isLenientlyEqualTo("""
                {"firstName": "Sanja", "phone": "+381605550301", "preferredLanguage": "en",
                 "reminderConsentAt": null, "marketingConsentAt": null}""");
        assertThat(post(entry, "client", "{}")).bodyJson().extractingPath("clientId").isEqualTo((int) client);

        confirmed(client, consultation, doctor, "10:00");
        assertThat(post(entry, "booked", "")).hasStatusOk().bodyJson().extractingPath("status").isEqualTo("BOOKED");
        assertThat(get("/api/waitlist", reception)).bodyJson().isEqualTo("[]");
        assertThat(get("/api/waitlist?finished=true", reception)).bodyJson().extractingPath("$.length()").isEqualTo(1);
        assertThat(post(entry, "client", "{}")).hasStatus(409);
    }

    @Test
    void anEntryCanBelongToAnExistingClient() {
        submit(SANJA.formatted("sr", true));
        long entry = jdbc.sql("SELECT id FROM waitlist_entry").query(Long.class).single();

        assertThat(post(entry, "client", "{\"clientId\": %d}".formatted(ana))).bodyJson()
                .extractingPath("clientId").isEqualTo((int) ana);
        assertThat(jdbc.sql("SELECT count(*) FROM client").query(Long.class).single()).isEqualTo(2);
    }

    @Test
    void receptionAddsAndChangesEntriesAndChangesAreAudited() {
        MvcTestResult added = send(HttpMethod.POST, "/api/waitlist", """
                {"firstName": "Vera", "lastName": "Test", "phone": "0605550302", "preferredLanguage": "sr",
                 "interest": "posle 16", "treatmentId": %d, "contactConsent": true}""".formatted(laser), reception);
        assertThat(added).hasStatus(201).bodyJson().isLenientlyEqualTo("""
                {"treatmentName": "Laser", "source": "RECEPTION", "status": "NEW"}""");
        int id = JsonPath.read(body(added), "$.id");
        String change = "{\"status\": \"CONTACTED\", \"treatmentId\": %d, \"note\": \"zvati sutra\", \"version\": 0}"
                .formatted(laser);

        assertThat(send(HttpMethod.PUT, "/api/waitlist/" + id, change, reception)).hasStatusOk();
        assertThat(send(HttpMethod.PUT, "/api/waitlist/" + id, change, reception)).hasStatus(409);
        assertThat(jdbc.sql("SELECT changes -> 'status' ->> 'to' FROM audit_log WHERE action = 'UPDATED' AND entity_type = 'WAITLIST_ENTRY'")
                .query(String.class).single()).isEqualTo("CONTACTED");
    }

    @Test
    void doctorsAndNursesDoNotSeeTheWaitlist() {
        assertThat(get("/api/waitlist", loggedIn("doktor"))).hasStatus(403);
        assertThat(get("/api/waitlist", loggedIn("sestra"))).hasStatus(403);
    }

    private MvcTestResult submit(String json) {
        return mvc.post().uri("/api/public/waitlist").contentType(MediaType.APPLICATION_JSON).content(json)
                .with(request -> {
                    request.setRemoteAddr(address);
                    return request;
                }).exchange();
    }

    private MvcTestResult preflight(String origin) {
        return mvc.options().uri("/api/public/waitlist").header("Origin", origin)
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "content-type").exchange();
    }

    private MvcTestResult post(long id, String action, String json) {
        return send(HttpMethod.POST, "/api/waitlist/" + id + "/" + action, json, reception);
    }

    private long entries() {
        return jdbc.sql("SELECT count(*) FROM waitlist_entry").query(Long.class).single();
    }
}
