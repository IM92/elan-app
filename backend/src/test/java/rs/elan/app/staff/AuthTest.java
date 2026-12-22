package rs.elan.app.staff;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import rs.elan.app.IntegrationTest;

class AuthTest extends IntegrationTest {

    private long staffId;

    @BeforeEach
    void setUp() {
        staffId = insertStaff("ana", "RECEPTION", "NURSE");
    }

    @Test
    void loginOpensSessionAndReturnsAllRoles() {
        MockHttpSession session = loggedIn("ana");

        assertThat(get("/api/auth/me", session)).hasStatusOk().bodyJson()
                .isLenientlyEqualTo("{\"username\": \"ana\", \"roles\": [\"RECEPTION\", \"NURSE\"]}");
    }

    @Test
    void loginIgnoresCaseAndSpacesInUsername() {
        assertThat(login(" Ana ", PASSWORD, new MockHttpSession())).hasStatusOk();
    }

    @Test
    void loginGivesTheSessionANewId() {
        MockHttpSession session = new MockHttpSession();
        String before = session.getId();

        login("ana", PASSWORD, session);

        assertThat(session.getId()).isNotEqualTo(before);
    }

    @Test
    void wrongPasswordAndUnknownUserGetTheSameSerbianAnswer() {
        var wrongPassword = login("ana", "pogresna-lozinka", new MockHttpSession());
        var unknownUser = login("nepoznata", PASSWORD, new MockHttpSession());

        assertThat(wrongPassword).hasStatus(401).hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson().extractingPath("detail").asString().startsWith("Pogrešno korisničko ime ili lozinka.");
        assertThat(unknownUser).hasStatus(401).bodyJson()
                .isStrictlyEqualTo(new String(wrongPassword.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8));
    }

    @Test
    void fiveFailuresBlockOnlyTheAddressTheyCameFrom() {
        for (int i = 0; i < 5; i++) {
            login("ana", "pogresna-lozinka", new MockHttpSession(), "10.8.0.1");
        }
        assertThat(login("ana", PASSWORD, new MockHttpSession(), "10.8.0.1")).hasStatus(401);

        assertThat(login("ana", PASSWORD, new MockHttpSession(), "10.8.0.2")).hasStatusOk();
    }

    @Test
    void oneAddressCannotTryManyAccounts() {
        for (int i = 0; i < 30; i++) {
            login("nepoznata" + i, "pogresna-lozinka", new MockHttpSession(), "10.8.0.3");
        }

        assertThat(login("ana", PASSWORD, new MockHttpSession(), "10.8.0.3")).hasStatus(401);
    }

    @Test
    void successfulLoginResetsTheFailureCount() {
        for (int round = 0; round < 2; round++) {
            for (int i = 0; i < 4; i++) {
                login("ana", "pogresna-lozinka", new MockHttpSession());
            }
            assertThat(login("ana", PASSWORD, new MockHttpSession())).hasStatusOk();
        }
    }

    @Test
    void inactiveStaffCannotLogIn() {
        jdbc.sql("UPDATE staff SET active = false").update();

        assertThat(login("ana", PASSWORD, new MockHttpSession())).hasStatus(401);
    }

    @Test
    void everythingElseNeedsASession() {
        assertThat(get("/api/auth/me", new MockHttpSession())).hasStatus(401)
                .bodyJson().extractingPath("detail").isEqualTo("Prijavite se da biste nastavili.");
    }

    @Test
    void writesWithoutCsrfTokenAreRefused() {
        assertThat(mvc.post().uri("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\": \"ana\", \"password\": \"%s\"}".formatted(PASSWORD)))
                .hasStatus(403);
    }

    @Test
    void logoutEndsTheSession() {
        MockHttpSession session = loggedIn("ana");

        assertThat(send(HttpMethod.POST, "/api/auth/logout", "", session)).hasStatus(204);
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void deactivationEndsOpenSessions() {
        MockHttpSession session = loggedIn("ana");

        jdbc.sql("UPDATE staff SET active = false").update();

        assertThat(get("/api/auth/me", session)).hasStatus(401);
    }

    @Test
    void changingOwnPasswordEndsOnlyOtherSessionsAndIsAudited() {
        MockHttpSession current = loggedIn("ana");
        MockHttpSession other = loggedIn("ana");

        assertThat(send(HttpMethod.POST, "/api/auth/password",
                "{\"currentPassword\": \"%s\", \"newPassword\": \"nova-lozinka-123\"}".formatted(PASSWORD), current))
                .hasStatus(204);

        assertThat(get("/api/auth/me", current)).hasStatusOk();
        assertThat(get("/api/auth/me", other)).hasStatus(401);
        assertThat(login("ana", PASSWORD, new MockHttpSession())).hasStatus(401);
        assertThat(login("ana", "nova-lozinka-123", new MockHttpSession())).hasStatusOk();
        assertThat(jdbc.sql("SELECT actor_id FROM audit_log WHERE action = 'PASSWORD_CHANGED' AND entity_id = ?")
                .param(staffId).query(Long.class).list()).containsExactly(staffId);
    }

    @Test
    void changingOwnPasswordNeedsTheCurrentOne() {
        assertThat(send(HttpMethod.POST, "/api/auth/password",
                "{\"currentPassword\": \"pogresna-lozinka\", \"newPassword\": \"nova-lozinka-123\"}", loggedIn("ana")))
                .hasStatus(400).bodyJson().extractingPath("errors[0].field").isEqualTo("currentPassword");
    }
}
