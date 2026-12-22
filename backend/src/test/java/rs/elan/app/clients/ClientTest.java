package rs.elan.app.clients;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import rs.elan.app.IntegrationTest;

class ClientTest extends IntegrationTest {

    private MockHttpSession reception;

    @BeforeEach
    void setUp() {
        insertStaff("recepcija", "RECEPTION");
        reception = loggedIn("recepcija");
    }

    @Test
    void newClientsAreServedInSerbianUnlessToldOtherwise() {
        assertThat(create("\"firstName\": \"Đurđa\", \"lastName\": \"Šćepanović\"")).hasStatus(201).bodyJson()
                .isLenientlyEqualTo("""
                        {"preferredLanguage": "sr", "reminderConsentAt": null, "marketingConsentAt": null}""");
        assertThat(create("\"firstName\": \"Anna\", \"lastName\": \"Test\", \"preferredLanguage\": \"ru\""))
                .hasStatus(201).bodyJson().extractingPath("preferredLanguage").isEqualTo("ru");
    }

    @Test
    void contactDetailsAreStoredInOneForm() {
        assertThat(create("""
                "firstName": " Ana ", "lastName": "Test", "phone": "060/555-0101", "instagram": "@Ana.Test",
                "email": "" """)).hasStatus(201).bodyJson().isLenientlyEqualTo("""
                {"firstName": "Ana", "phone": "+381605550101", "instagram": "ana.test", "email": null}""");
    }

    @ParameterizedTest
    @CsvSource({"phone, 12", "phone, abc", "instagram, ana test", "email, ana"})
    void invalidContactDetailsAreRefused(String field, String value) {
        assertThat(create("\"firstName\": \"Ana\", \"lastName\": \"Test\", \"%s\": \"%s\"".formatted(field, value)))
                .hasStatus(400).bodyJson().extractingPath("errors[0].field").isEqualTo(field);
    }

    @ParameterizedTest
    @ValueSource(strings = {"scepan", "ŠĆEP", "djana", "0605550101", "+381 60 555 01", "@djana", "555-0101"})
    void searchFindsNamesWithoutAccentsPhonesAndInstagram(String text) {
        create("""
                "firstName": "Djana", "lastName": "Šćepanović", "phone": "0605550101", "instagram": "djana_s" """);
        create("\"firstName\": \"Ivana\", \"lastName\": \"Test\", \"phone\": \"0605559999\"");

        assertThat(send(HttpMethod.POST, "/api/clients/search", "{\"text\": \"%s\"}".formatted(text), reception))
                .hasStatusOk().bodyJson().extractingPath("[*].firstName").asArray().containsExactly("Djana");
    }

    @Test
    void consentKeepsItsOriginalTimeAndChangesAreAudited() {
        create("\"firstName\": \"Ana\", \"lastName\": \"Test\"", true);
        String givenAt = jdbc.sql("SELECT reminder_consent_at::text FROM client").query(String.class).single();

        assertThat(update(0, "\"firstName\": \"Ana\", \"lastName\": \"Novo\"", true))
                .hasStatusOk();
        assertThat(jdbc.sql("SELECT reminder_consent_at::text FROM client").query(String.class).single())
                .isEqualTo(givenAt);
        assertThat(jdbc.sql("SELECT changes::text FROM audit_log WHERE action = 'UPDATED' AND entity_type = 'CLIENT'")
                .query(String.class).single()).isEqualTo("{\"lastName\": {\"to\": \"Novo\", \"from\": \"Test\"}}");

        assertThat(update(1, "\"firstName\": \"Ana\", \"lastName\": \"Novo\"")).hasStatusOk()
                .bodyJson().extractingPath("reminderConsentAt").isNull();
    }

    @Test
    void savingAnOutdatedFormIsAConflict() {
        create("\"firstName\": \"Ana\", \"lastName\": \"Test\"");
        update(0, "\"firstName\": \"Ana\", \"lastName\": \"Novo\"");

        assertThat(update(0, "\"firstName\": \"Ana\", \"lastName\": \"Staro\"")).hasStatus(409);
    }

    @ParameterizedTest
    @ValueSource(strings = {"DOCTOR", "NURSE"})
    void onlyReceptionAndAdminsOpenClientRecords(String role) {
        create("\"firstName\": \"Ana\", \"lastName\": \"Test\"");
        insertStaff("osoba", role);
        MockHttpSession session = loggedIn("osoba");

        assertThat(get("/api/clients/1", session)).hasStatus(403);
        assertThat(send(HttpMethod.POST, "/api/clients/search", "{\"text\": \"ana\"}", session)).hasStatus(403);
        assertThat(get("/api/clients/1", reception)).hasStatusOk();
    }

    private MvcTestResult create(String fields) {
        return create(fields, false);
    }

    private MvcTestResult create(String fields, boolean reminderConsent) {
        return send(HttpMethod.POST, "/api/clients", client(fields, reminderConsent), reception);
    }

    private MvcTestResult update(long version, String fields) {
        return update(version, fields, false);
    }

    private MvcTestResult update(long version, String fields, boolean reminderConsent) {
        return send(HttpMethod.PUT, "/api/clients/1", "{\"version\": %d, \"client\": %s}"
                .formatted(version, client(fields, reminderConsent)), reception);
    }

    private static String client(String fields, boolean reminderConsent) {
        return "{%s, \"reminderConsent\": %s, \"marketingConsent\": false}".formatted(fields, reminderConsent);
    }
}
