package rs.elan.app.tasks;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import rs.elan.app.IntegrationTest;

class TaskTest extends IntegrationTest {

    private long nurse;
    private MockHttpSession admin;
    private MockHttpSession reception;
    private MockHttpSession nurseSession;
    private MockHttpSession doctor;

    @BeforeEach
    void setUp() {
        insertStaff("admin", "ADMIN");
        insertStaff("recepcija", "RECEPTION");
        nurse = insertStaff("sestra", "NURSE");
        insertStaff("doktor", "DOCTOR");
        admin = loggedIn("admin");
        reception = loggedIn("recepcija");
        nurseSession = loggedIn("sestra");
        doctor = loggedIn("doktor");
    }

    @Test
    void peopleSeeWhatConcernsThemAndWhatTheyAskedFor() {
        create("\"title\": \"Za sestru\", \"assignedTo\": " + nurse);
        create("\"title\": \"Za lekare\", \"assignedRole\": \"DOCTOR\", \"dueOn\": \"2030-01-02\"");
        create("\"title\": \"Za sve\", \"dueOn\": \"2030-01-01\"");

        assertThat(titles(nurseSession, false)).containsExactly("Za sve", "Za sestru");
        assertThat(titles(doctor, false)).containsExactly("Za sve", "Za lekare");
        assertThat(titles(reception, false)).containsExactly("Za sve", "Za lekare", "Za sestru");
        assertThat(titles(admin, false)).hasSize(3);
        assertThat(send(HttpMethod.POST, "/api/tasks/1/done", "", doctor)).hasStatus(404);
    }

    @Test
    void whoeverSeesATaskCanFinishAndReopenIt() {
        create("\"title\": \"Za sestru\", \"assignedTo\": " + nurse);

        assertThat(send(HttpMethod.POST, "/api/tasks/1/done", "", nurseSession)).hasStatusOk().bodyJson()
                .extractingPath("doneByName").isEqualTo("Test sestra");
        assertThat(send(HttpMethod.POST, "/api/tasks/1/done", "", reception)).bodyJson()
                .extractingPath("doneByName").isEqualTo("Test sestra");
        assertThat(titles(nurseSession, false)).isEmpty();
        assertThat(titles(nurseSession, true)).containsExactly("Za sestru");

        assertThat(send(HttpMethod.POST, "/api/tasks/1/reopen", "", nurseSession)).bodyJson()
                .extractingPath("doneAt").isNull();
    }

    @Test
    void onlyTheCreatorAndAdministratorsChangeOrDeleteATask() {
        create("\"title\": \"Za sve\"");
        String change = "{\"task\": {\"title\": \"Novo\", \"assignedRole\": \"NURSE\"}, \"version\": %d}";

        assertThat(send(HttpMethod.PUT, "/api/tasks/1", change.formatted(0), nurseSession)).hasStatus(403);
        assertThat(send(HttpMethod.DELETE, "/api/tasks/1", "", nurseSession)).hasStatus(403);
        assertThat(send(HttpMethod.PUT, "/api/tasks/1", change.formatted(0), reception)).hasStatusOk();
        assertThat(send(HttpMethod.PUT, "/api/tasks/1", change.formatted(0), admin)).hasStatus(409);
        assertThat(send(HttpMethod.DELETE, "/api/tasks/1", "", admin)).hasStatus(204);
        assertThat(titles(admin, false)).isEmpty();
    }

    @Test
    void aTaskGoesToOnePersonOrOneRoleAndNotToSomebodyWhoLeft() {
        assertThat(create("\"title\": \"X\", \"assignedRole\": \"NURSE\", \"assignedTo\": " + nurse)).hasStatus(400);
        jdbc.sql("UPDATE staff SET active = false WHERE id = ?").param(nurse).update();
        assertThat(create("\"title\": \"X\", \"assignedTo\": " + nurse)).hasStatus(409);
        assertThat(get("/api/tasks/assignees", reception)).bodyJson().extractingPath("[*].name").asArray()
                .containsExactly("Test admin", "Test doktor", "Test recepcija");
    }

    private MvcTestResult create(String fields) {
        return send(HttpMethod.POST, "/api/tasks", "{" + fields + "}", reception);
    }

    private List<Object> titles(MockHttpSession session, boolean done) {
        try {
            return JsonPath.read(get("/api/tasks?done=" + done, session).getResponse()
                    .getContentAsString(StandardCharsets.UTF_8), "$[*].title");
        } catch (UnsupportedEncodingException e) {
            throw new AssertionError(e);
        }
    }
}
