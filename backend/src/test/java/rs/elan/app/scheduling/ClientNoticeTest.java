package rs.elan.app.scheduling;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import rs.elan.app.common.ClinicTime;

/** When the clinic cannot keep an appointment, the reception sees whom to call and what to offer. */
class ClientNoticeTest extends SchedulingTest {

    private MockHttpSession admin;

    @BeforeEach
    void setUpAdmin() {
        insertStaff("admin", "ADMIN");
        admin = loggedIn("admin");
        jdbc.sql("UPDATE client SET phone = '+38160555777' WHERE id = ?").param(ana).update();
    }

    @Test
    void anAbsenceListsTheAppointmentsItTouchesUntilItIsRemoved() {
        long touched = confirmed(ana, consultation, doctor, "10:00");
        confirmed(mila, consultation, doctor, "11:00");
        assertThat(impossible()).isEmpty();

        long absence = absent("09:30", "10:15");

        assertThat(impossible()).containsExactly((int) touched);
        assertThat(send(HttpMethod.DELETE, "/api/absences/" + absence, "", admin)).hasStatus(204);
        assertThat(impossible()).isEmpty();
    }

    @Test
    void closuresChangedHoursAndPeopleWhoLeftCountToo() {
        long id = confirmed(ana, consultation, doctor, "10:00");

        jdbc.sql("INSERT INTO closure (first_day, last_day, reason) VALUES (?, ?, 'Praznik')")
                .params(MONDAY, MONDAY).update();
        assertThat(impossible()).containsExactly((int) id);
        jdbc.sql("DELETE FROM closure").update();
        assertThat(impossible()).isEmpty();

        jdbc.sql("UPDATE working_hours SET ends_at = '10:15'").update();
        assertThat(impossible()).containsExactly((int) id);
        jdbc.sql("UPDATE working_hours SET ends_at = '10:30'").update();
        assertThat(impossible()).isEmpty();

        jdbc.sql("UPDATE staff SET active = false WHERE id = ?").param(doctor).update();
        assertThat(impossible()).containsExactly((int) id);
    }

    @Test
    void theClientIsOfferedTheSameTimeOnTheNextFreeDaysAndMovesToTheChosenOne() {
        long id = confirmed(ana, consultation, doctor, "10:00");
        absent("00:00", "23:59");

        MvcTestResult notice = notice(id);

        assertThat(notice).hasStatusOk().bodyJson().extractingPath("$.phone").isEqualTo("+38160555777");
        assertThat(offers(notice)).containsExactly(
                at("10:00").atZone(ClinicTime.ZONE).plusWeeks(1).toInstant().toString(),
                at("10:00").atZone(ClinicTime.ZONE).plusWeeks(2).toInstant().toString(),
                at("10:00").atZone(ClinicTime.ZONE).plusWeeks(3).toInstant().toString());
        String text = JsonPath.read(body(notice), "$.text");
        assertThat(text).contains("ne možemo da održimo", "ponedeljak", " u 10:00 (Test doktor);").doesNotContain("Konsultacija", "{");

        assertThat(send(HttpMethod.PUT, "/api/appointments/" + id + "/slot",
                "{\"staffId\": %d, \"startsAt\": \"%s\", \"version\": %d, \"clientInformed\": true}"
                        .formatted(doctor, offers(notice).getFirst(), versionOf(id)), reception))
                .hasStatusOk().bodyJson().extractingPath("$.informClient").isEqualTo(false);
        assertThat(impossible()).isEmpty();
        assertThat(toInform()).isEmpty();
    }

    @Test
    void daysOnWhichTheClientAlreadyComesAreNotOffered() {
        long nextWeek = confirmed(ana, laser, doctor, "11:00");
        shift(nextWeek, "7 days");
        long id = confirmed(ana, consultation, doctor, "10:00");
        absent("00:00", "23:59");

        assertThat(offers(notice(id))).hasSize(3)
                .doesNotContain(at("10:00").atZone(ClinicTime.ZONE).plusWeeks(1).toInstant().toString());
        assertThat(statusOf(nextWeek)).isEqualTo("CONFIRMED");
    }

    @Test
    void withoutFreeSlotsTheTextOffersNone() {
        long id = confirmed(ana, consultation, doctor, "10:00");
        jdbc.sql("DELETE FROM working_hours").update();

        assertThat(notice(id)).bodyJson().extractingPath("$.offers").asArray().isEmpty();
        assertThat((String) JsonPath.read(body(notice(id)), "$.text")).contains("Predložite nam");
    }

    @Test
    void whatTheClinicCancelsStaysOnTheListUntilTheClientKnows() {
        long byClinic = confirmed(ana, consultation, doctor, "10:00");
        long byClient = confirmed(mila, consultation, doctor, "11:00");

        cancel(byClinic, false);
        cancel(byClient, true);

        assertThat(toInform()).containsExactly((int) byClinic);
        assertThat(offers(notice(byClinic)).getFirst())
                .isEqualTo(at("10:00").atZone(ClinicTime.ZONE).plusWeeks(1).toInstant().toString());
        assertThat(action(byClinic, "informed")).hasStatusOk();
        assertThat(toInform()).isEmpty();
        assertThat(jdbc.sql("SELECT count(*) FROM audit_log WHERE changes -> 'informClient' ->> 'to' = 'false' "
                + "AND action = 'UPDATED'").query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void lettingGoOfAHeldSlotNeedsNoCall() {
        long id = ((Number) JsonPath.read(body(hold(ana, consultation, doctor, "10:00")), "$.id")).longValue();

        action(id, "cancel");

        assertThat(toInform()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"sr, Novo vreme: ponedeljak", "en, The new time: Monday", "ru, Новое время: понедельник",
            "uk, Новий час: понеділок"})
    void aMovedAppointmentIsAnnouncedInTheClientsLanguage(String language, String expected) {
        long id = confirmed(ana, consultation, doctor, "10:00");
        jdbc.sql("UPDATE client SET preferred_language = ? WHERE id = ?").params(language, ana).update();

        assertThat(send(HttpMethod.PUT, "/api/appointments/" + id + "/slot",
                "{\"staffId\": %d, \"startsAt\": \"%s\", \"version\": %d}"
                        .formatted(doctor, at("11:00"), versionOf(id)), reception)).hasStatusOk();

        assertThat(toInform()).containsExactly((int) id);
        assertThat((String) JsonPath.read(body(notice(id)), "$.text")).contains(expected, "11:00");
        assertThat(notice(id)).bodyJson().extractingPath("$.offers").asArray().isEmpty();
    }

    @Test
    void onlyThoseWhoBookSeePhoneNumbersAndLists() {
        long id = confirmed(ana, consultation, doctor, "10:00");
        MockHttpSession doctorSession = loggedIn("doktor");

        for (String path : List.of("impossible", "to-inform", id + "/client-notice")) {
            assertThat(get("/api/appointments/" + path, doctorSession)).hasStatus(403);
        }
        assertThat(send(HttpMethod.POST, "/api/appointments/" + id + "/informed", "", doctorSession)).hasStatus(403);
    }

    private long absent(String from, String to) {
        MvcTestResult created = send(HttpMethod.POST, "/api/absences",
                "{\"staffId\": %d, \"startsAt\": \"%s\", \"endsAt\": \"%s\"}".formatted(doctor, at(from), at(to)),
                admin);
        assertThat(created).hasStatus(201);
        return ((Number) JsonPath.read(body(created), "$.id")).longValue();
    }

    private void cancel(long id, boolean byClient) {
        assertThat(send(HttpMethod.POST, "/api/appointments/" + id + "/cancel",
                "{\"byClient\": " + byClient + "}", reception)).hasStatusOk();
    }

    private MvcTestResult notice(long id) {
        return get("/api/appointments/" + id + "/client-notice", reception);
    }

    private static List<String> offers(MvcTestResult notice) {
        return JsonPath.read(body(notice), "$.offers[*].startsAt");
    }

    private List<Integer> impossible() {
        return JsonPath.read(body(get("/api/appointments/impossible", reception)), "$[*].id");
    }

    private List<Integer> toInform() {
        return JsonPath.read(body(get("/api/appointments/to-inform", reception)), "$[*].id");
    }

    private long versionOf(long id) {
        return jdbc.sql("SELECT version FROM appointment WHERE id = ?").param(id).query(Long.class).single();
    }
}
