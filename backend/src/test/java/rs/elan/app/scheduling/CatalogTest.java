package rs.elan.app.scheduling;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import rs.elan.app.IntegrationTest;

class CatalogTest extends IntegrationTest {

    private static final String TREATMENT = """
            {"name": "Nega", "durationMin": 60, "bufferMin": 15, "performedBy": ["NURSE", "DOCTOR"],
             "roomType": "nega", "consultation": false, "requiresPriorConsultation": false%s}""";

    private long adminId;
    private MockHttpSession admin;

    @BeforeEach
    void setUp() {
        adminId = insertStaff("admin", "ADMIN");
        admin = loggedIn("admin");
    }

    @Test
    void treatmentGetsTheDefaultStaffBufferAndCanBeChanged() {
        assertThat(post("/api/treatments", TREATMENT.formatted(""))).hasStatus(201).bodyJson().isLenientlyEqualTo("""
                {"staffBufferMin": 5, "performedBy": ["DOCTOR", "NURSE"], "deviceType": null, "active": true}""");

        String changed = TREATMENT.formatted(", \"staffBufferMin\": 0, \"deviceType\": \"laser\"");
        assertThat(put("/api/treatments/1", "{\"treatment\": %s, \"active\": false, \"version\": 0}".formatted(changed)))
                .hasStatusOk().bodyJson().isLenientlyEqualTo("""
                        {"staffBufferMin": 0, "deviceType": "laser", "active": false, "version": 1}""");
        assertThat(put("/api/treatments/1", "{\"treatment\": %s, \"active\": true, \"version\": 0}".formatted(changed)))
                .hasStatus(409);
        assertThat(get("/api/treatments", admin)).bodyJson().extractingPath("[*].name").asArray()
                .containsExactly("Nega");
    }

    @Test
    void namesInOtherLanguagesAreOptional() {
        assertThat(post("/api/treatments", TREATMENT.formatted(", \"nameEn\": \" Care \", \"nameRu\": \" \"")))
                .hasStatus(201).bodyJson().isLenientlyEqualTo("""
                        {"name": "Nega", "nameEn": "Care", "nameRu": null, "nameUk": null}""");
    }

    @Test
    void consultationCannotRequireAConsultation() {
        assertThat(post("/api/treatments",
                TREATMENT.formatted("").replace("false", "true"))).hasStatus(400)
                .bodyJson().extractingPath("errors[0].field").isEqualTo("requiresPriorConsultation");
    }

    @Test
    void roomsAndDevicesCanBeAddedAndChanged() {
        assertThat(post("/api/rooms", "{\"name\": \"Soba 1\", \"roomType\": \"nega\"}")).hasStatus(201);
        assertThat(post("/api/rooms", "{\"name\": \"Soba 1\", \"roomType\": \"nega\"}")).hasStatus(409)
                .bodyJson().extractingPath("detail").isEqualTo("Ovaj naziv je već zauzet.");
        assertThat(put("/api/rooms/1",
                "{\"room\": {\"name\": \"Soba A\", \"roomType\": \"laser\"}, \"active\": true, \"version\": 0}"))
                .hasStatusOk();
        assertThat(get("/api/rooms", admin)).bodyJson().extractingPath("[0].name").isEqualTo("Soba A");

        assertThat(post("/api/devices", "{\"name\": \"Laser\", \"deviceType\": \"laser\", \"homeRoomId\": 1}"))
                .hasStatus(201).bodyJson().extractingPath("homeRoomId").isEqualTo(1);
        assertThat(post("/api/devices", "{\"name\": \"Drugi\", \"deviceType\": \"laser\", \"homeRoomId\": 9}"))
                .hasStatus(404);
        assertThat(put("/api/devices/1",
                "{\"device\": {\"name\": \"Laser\", \"deviceType\": \"laser\"}, \"active\": true, \"version\": 0}"))
                .hasStatusOk().bodyJson().extractingPath("homeRoomId").isNull();
        assertThat(get("/api/devices", admin)).bodyJson().extractingPath("[*].name").asArray()
                .containsExactly("Laser");
    }

    @Test
    void workingWeekIsReplacedAsAWhole() {
        String path = "/api/staff/" + adminId + "/working-hours";
        assertThat(put(path, week("MONDAY", "13:00", "17:00", "MONDAY", "09:00", "13:00"))).hasStatusOk();
        assertThat(put(path, week("FRIDAY", "09:00", "13:00", "MONDAY", "09:00", "13:00"))).hasStatusOk();

        assertThat(get(path, admin)).bodyJson().isStrictlyEqualTo("""
                {"shifts": [{"dayOfWeek": "MONDAY", "startsAt": "09:00:00", "endsAt": "13:00:00"},
                            {"dayOfWeek": "FRIDAY", "startsAt": "09:00:00", "endsAt": "13:00:00"}]}""");
        // The database must hold the clinic's wall-clock time, whatever time zone the server runs in.
        assertThat(jdbc.sql("SELECT DISTINCT starts_at::text FROM working_hours").query(String.class).list())
                .containsExactly("09:00:00");
    }

    @ParameterizedTest
    @CsvSource({"MONDAY,09:00,13:00,MONDAY,12:00,15:00", "MONDAY,09:00,13:00,TUESDAY,15:00,12:00"})
    void impossibleWorkingWeeksAreRefused(String day1, String from1, String to1, String day2, String from2,
            String to2) {
        assertThat(put("/api/staff/" + adminId + "/working-hours", week(day1, from1, to1, day2, from2, to2)))
                .hasStatus(400);
    }

    @Test
    void absencesAndClosuresCanBeAddedListedAndRemoved() {
        assertThat(post("/api/absences", """
                {"staffId": %d, "startsAt": "2030-05-06T08:00:00Z", "endsAt": "2030-05-07T08:00:00Z"}"""
                .formatted(adminId))).hasStatus(201);
        assertThat(post("/api/absences", """
                {"staffId": %d, "startsAt": "2030-05-06T08:00:00Z", "endsAt": "2030-05-06T08:00:00Z"}"""
                .formatted(adminId))).hasStatus(400);
        assertThat(get("/api/absences?from=2030-05-07&to=2030-05-08", admin)).bodyJson().extractingPath("$").asArray()
                .hasSize(1);
        assertThat(delete("/api/absences/1")).hasStatus(204);
        assertThat(get("/api/absences?from=2030-05-07&to=2030-05-08", admin)).bodyJson().extractingPath("$").asArray()
                .isEmpty();

        assertThat(post("/api/closures",
                "{\"firstDay\": \"2030-01-01\", \"lastDay\": \"2030-01-02\", \"reason\": \"Nova godina\"}"))
                .hasStatus(201);
        assertThat(post("/api/closures",
                "{\"firstDay\": \"2030-01-02\", \"lastDay\": \"2030-01-01\", \"reason\": \"Obrnuto\"}"))
                .hasStatus(400);
        assertThat(get("/api/closures", admin)).bodyJson().extractingPath("[0].reason").isEqualTo("Nova godina");
        assertThat(delete("/api/closures/1")).hasStatus(204);
    }

    @Test
    void othersCanReadButNotChange() {
        insertStaff("recepcija", "RECEPTION");
        MockHttpSession reception = loggedIn("recepcija");

        for (String path : new String[] {"/api/treatments", "/api/rooms", "/api/devices", "/api/closures",
                "/api/absences?from=2030-05-07&to=2030-05-08", "/api/staff/" + adminId + "/working-hours"}) {
            assertThat(get(path, reception)).hasStatusOk();
        }
        String room = "{\"name\": \"Soba\", \"roomType\": \"nega\"}";
        String device = "{\"name\": \"Laser\", \"deviceType\": \"laser\"}";
        String absence = """
                {"staffId": %d, "startsAt": "2030-05-06T08:00:00Z", "endsAt": "2030-05-07T08:00:00Z"}"""
                .formatted(adminId);
        String closure = "{\"firstDay\": \"2030-01-01\", \"lastDay\": \"2030-01-02\", \"reason\": \"Praznik\"}";
        String update = "{\"%s\": %s, \"active\": true, \"version\": 0}";
        assertForbidden(HttpMethod.POST, "/api/treatments", TREATMENT.formatted(""), reception);
        assertForbidden(HttpMethod.PUT, "/api/treatments/1", update.formatted("treatment", TREATMENT.formatted("")),
                reception);
        assertForbidden(HttpMethod.POST, "/api/rooms", room, reception);
        assertForbidden(HttpMethod.PUT, "/api/rooms/1", update.formatted("room", room), reception);
        assertForbidden(HttpMethod.POST, "/api/devices", device, reception);
        assertForbidden(HttpMethod.PUT, "/api/devices/1", update.formatted("device", device), reception);
        assertForbidden(HttpMethod.PUT, "/api/staff/" + adminId + "/working-hours", "{\"shifts\": []}", reception);
        assertForbidden(HttpMethod.POST, "/api/absences", absence, reception);
        assertForbidden(HttpMethod.DELETE, "/api/absences/1", "", reception);
        assertForbidden(HttpMethod.POST, "/api/closures", closure, reception);
        assertForbidden(HttpMethod.DELETE, "/api/closures/1", "", reception);
    }

    private void assertForbidden(HttpMethod method, String path, String json, MockHttpSession session) {
        assertThat(send(method, path, json, session)).as("%s %s", method, path).hasStatus(403);
    }

    private MvcTestResult post(String path, String json) {
        return send(HttpMethod.POST, path, json, admin);
    }

    private MvcTestResult put(String path, String json) {
        return send(HttpMethod.PUT, path, json, admin);
    }

    private MvcTestResult delete(String path) {
        return send(HttpMethod.DELETE, path, "", admin);
    }

    private static String week(String... parts) {
        String shift = "{\"dayOfWeek\": \"%s\", \"startsAt\": \"%s\", \"endsAt\": \"%s\"}";
        return "{\"shifts\": [%s, %s]}".formatted(shift.formatted(parts[0], parts[1], parts[2]),
                shift.formatted(parts[3], parts[4], parts[5]));
    }
}
