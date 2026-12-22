package rs.elan.app.staff;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import rs.elan.app.IntegrationTest;

class StaffTest extends IntegrationTest {

    private long adminId;
    private MockHttpSession admin;

    @BeforeEach
    void setUp() {
        adminId = insertStaff("admin", "ADMIN");
        admin = loggedIn("admin");
    }

    @Test
    void adminCreatesStaffWithSeveralRolesAndItIsAudited() {
        assertThat(create("petra", "[\"ADMIN\", \"DOCTOR\"]", "pocetna-lozinka")).hasStatus(201).bodyJson()
                .isLenientlyEqualTo("""
                        {"username": "petra", "firstName": "Petra", "roles": ["ADMIN", "DOCTOR"], "active": true}""");

        assertThat(login("petra", "pocetna-lozinka", new MockHttpSession())).hasStatusOk();
        assertThat(get("/api/audit", admin)).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"entries": [{"actorId": %d, "action": "CREATED", "entityType": "STAFF",
                  "changes": {"roles": {"from": null, "to": "ADMIN, DOCTOR"}}}]}""".formatted(adminId));
        assertThat(jdbc.sql("SELECT changes::text FROM audit_log").query(String.class).single())
                .doesNotContain("bcrypt").doesNotContain("pocetna-lozinka");
    }

    @ParameterizedTest
    @ValueSource(strings = {"RECEPTION", "DOCTOR", "NURSE"})
    void onlyAdminsManageStaffAndReadTheAuditLog(String role) {
        insertStaff("osoba", role);
        MockHttpSession session = loggedIn("osoba");

        assertThat(get("/api/staff", session)).hasStatus(403);
        assertThat(get("/api/audit", session)).hasStatus(403);
        assertThat(update(adminId, "[\"ADMIN\"]", true, 0, session)).hasStatus(403);
        assertThat(send(HttpMethod.POST, "/api/staff/" + adminId + "/password",
                "{\"password\": \"nova-lozinka-123\"}", session)).hasStatus(403);
        assertThat(create("petra", "[\"ADMIN\"]", "pocetna-lozinka", session)).hasStatus(403);
    }

    @Test
    void takenUsernameIsAConflict() {
        assertThat(create("admin", "[\"NURSE\"]", "pocetna-lozinka")).hasStatus(409)
                .bodyJson().extractingPath("detail").isEqualTo("Korisničko ime je već zauzeto.");
    }

    @Test
    void invalidFieldsAreListedInSerbian() {
        assertThat(send(HttpMethod.POST, "/api/staff", """
                {"username": "Š", "firstName": " ", "lastName": "P", "roles": [], "password": "x"}""", admin))
                .hasStatus(400).bodyJson().extractingPath("errors[*].field").asArray()
                .containsExactlyInAnyOrder("username", "firstName", "roles");
    }

    @ParameterizedTest
    @ValueSource(strings = {"prekratka", "ššššššššššššššššššššššššššššššššššššš"})
    void passwordMustFitTheRules(String password) {
        assertThat(create("petra", "[\"NURSE\"]", password)).hasStatus(400)
                .bodyJson().extractingPath("errors[0].field").isEqualTo("password");
    }

    @Test
    void roleChangeAppliesToOpenSessionsAtOnceAndAuditsOldAndNew() {
        long id = insertStaff("petra", "ADMIN");
        MockHttpSession petra = loggedIn("petra");

        assertThat(update(id, "[\"NURSE\"]", true, 0, admin)).hasStatusOk()
                .bodyJson().extractingPath("version").isEqualTo(1);

        assertThat(get("/api/staff", petra)).hasStatus(403);
        assertThat(jdbc.sql("SELECT changes -> 'roles' ->> 'from' || ' > ' || (changes -> 'roles' ->> 'to') "
                + "FROM audit_log").query(String.class).single()).isEqualTo("ADMIN > NURSE");
    }

    @Test
    void savingAnOutdatedFormIsAConflict() {
        long id = insertStaff("petra", "NURSE");
        update(id, "[\"DOCTOR\"]", true, 0, admin);

        assertThat(update(id, "[\"RECEPTION\"]", true, 0, admin)).hasStatus(409);
    }

    @Test
    void lastActiveAdminCannotBeRemoved() {
        assertThat(update(adminId, "[\"NURSE\"]", true, 0, admin)).hasStatus(409);
        assertThat(update(adminId, "[\"ADMIN\"]", false, 0, admin)).hasStatus(409)
                .bodyJson().extractingPath("detail").isEqualTo("Mora da postoji bar jedan aktivan administrator.");
        assertThat(get("/api/staff", admin)).hasStatusOk();
    }

    @Test
    void twoAdminsCannotRemoveEachOtherAtTheSameTime() throws Exception {
        long otherId = insertStaff("petra", "ADMIN");
        MockHttpSession petra = loggedIn("petra");
        Callable<Integer> first = () -> update(otherId, "[\"NURSE\"]", true, 0, admin).getResponse().getStatus();
        Callable<Integer> second = () -> update(adminId, "[\"NURSE\"]", true, 0, petra).getResponse().getStatus();

        try (var executor = Executors.newFixedThreadPool(2)) {
            for (var result : executor.invokeAll(List.of(first, second))) {
                result.get();
            }
        }

        assertThat(jdbc.sql("SELECT count(*) FROM staff_role WHERE role = 'ADMIN'").query(Long.class).single())
                .isEqualTo(1);
    }

    @Test
    void passwordResetEndsSessionsAndUnlocksTheAccount() {
        long id = insertStaff("petra", "NURSE");
        MockHttpSession petra = loggedIn("petra");
        for (int i = 0; i < 5; i++) {
            login("petra", "pogresna-lozinka", new MockHttpSession());
        }

        assertThat(send(HttpMethod.POST, "/api/staff/" + id + "/password",
                "{\"password\": \"nova-lozinka-123\"}", admin)).hasStatus(204);

        assertThat(get("/api/auth/me", petra)).hasStatus(401);
        assertThat(login("petra", "nova-lozinka-123", new MockHttpSession())).hasStatusOk();
    }

    @Test
    void unknownStaffIsNotFound() {
        assertThat(update(999, "[\"NURSE\"]", true, 0, admin)).hasStatus(404);
    }

    private MvcTestResult create(String username, String roles, String password) {
        return create(username, roles, password, admin);
    }

    private MvcTestResult create(String username, String roles, String password, MockHttpSession session) {
        return send(HttpMethod.POST, "/api/staff", """
                {"username": "%s", "firstName": "Petra", "lastName": "Probna", "roles": %s, "password": "%s"}"""
                .formatted(username, roles, password), session);
    }

    private MvcTestResult update(long id, String roles, boolean active,
            long version, MockHttpSession session) {
        return send(HttpMethod.PUT, "/api/staff/" + id, """
                {"firstName": "Petra", "lastName": "Probna", "roles": %s, "active": %s, "version": %d}"""
                .formatted(roles, active, version), session);
    }
}
