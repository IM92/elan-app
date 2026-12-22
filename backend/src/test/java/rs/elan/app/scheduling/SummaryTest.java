package rs.elan.app.scheduling;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.json.JsonCompareMode;

class SummaryTest extends SchedulingTest {

    @Test
    void countsVisitsAndRoomUseIncludingCleaning() {
        nurseWorksToo();
        confirmed(ana, consultation, doctor, "09:00");
        long missed = confirmed(mila, laser, nurse, "09:00");
        jdbc.sql("UPDATE appointment SET status = 'NO_SHOW' WHERE id = ?").param(missed).update();
        long done = confirmed(mila, laser, nurse, "11:00");
        jdbc.sql("UPDATE appointment SET status = 'COMPLETED' WHERE id = ?").param(done).update();
        hold(ana, consultation, doctor, "10:00");
        insertStaff("vlasnica", "ADMIN");

        // Both people work from 9 to 12, but the clinic is open for three hours, not six.
        assertThat(get("/api/appointments/summary?from=" + MONDAY + "&to=" + MONDAY, loggedIn("vlasnica")))
                .hasStatusOk().bodyJson().isEqualTo("""
                        {"booked": 2, "completed": 1, "cancelled": 0, "noShows": 1, "unclosed": 0, "openMinutes": 180, "rooms": [
                          {"roomId": 2, "roomName": "Laser soba", "usedMinutes": 60},
                          {"roomId": 1, "roomName": "Ordinacija 1", "usedMinutes": 45}]}""",
                        JsonCompareMode.STRICT);
    }

    @Test
    void countsWhatWasConfirmedAndThenCancelled() {
        action(confirmed(ana, consultation, doctor, "09:00"), "cancel");
        action(((Number) JsonPath.read(body(hold(mila, consultation, doctor, "10:00")), "$.id")).longValue(), "cancel");
        insertStaff("vlasnica", "ADMIN");
        MockHttpSession owner = loggedIn("vlasnica");

        assertThat(get("/api/appointments/summary?from=" + MONDAY + "&to=" + MONDAY, owner)).bodyJson()
                .isLenientlyEqualTo("""
                        {"booked": 0, "cancelled": 1}""");
        assertThat(get("/api/appointments/summary?from=" + MONDAY.plusDays(1) + "&to=" + MONDAY.plusDays(1), owner))
                .bodyJson().extractingPath("cancelled").isEqualTo(0);
    }

    @Test
    void showsVisitsThatNobodyClosed() {
        long id = confirmed(ana, consultation, doctor, "09:00");
        shift(id, "-21 days");
        insertStaff("vlasnica", "ADMIN");

        assertThat(get("/api/appointments/summary?from=" + MONDAY.minusDays(21) + "&to=" + MONDAY.minusDays(21),
                loggedIn("vlasnica"))).bodyJson().extractingPath("unclosed").isEqualTo(1);
    }

    @Test
    void isOnlyForAdministrators() {
        assertThat(get("/api/appointments/summary?from=" + MONDAY + "&to=" + MONDAY, reception)).hasStatus(403);
    }
}
