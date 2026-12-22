package rs.elan.app.scheduling;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import rs.elan.app.common.ClinicTime;

class AvailabilityTest extends SchedulingTest {

    @Test
    void slotsFillTheShiftIncludingTheStaffBuffer() {
        // 30 minutes + 5 for the doctor: 11:15 ends at 11:50, 11:30 would end at 12:05.
        assertThat(times(consultation)).startsWith("09:00", "09:15").endsWith("11:00", "11:15").hasSize(10);
    }

    @Test
    void roomBufferBlocksTheRoomAndStaffBufferThePerson() {
        nurseWorksToo();
        confirmed(ana, laser, nurse, "10:00");

        // The laser room is taken until 11:00 (30 + 30 of cleaning), for the doctor as well.
        assertThat(times(laser)).contains("11:00").doesNotContain("10:00", "10:15", "10:30", "10:45");
        // The doctor is not affected; a slot that would run into the 10:00 visit needs cleaning until then.
        assertThat(times(consultation)).contains("10:00", "10:15");
    }

    @Test
    void staffIsFreeAgainAfterTheStaffBufferWhileTheRoomIsStillBeingCleaned() {
        confirmed(ana, laser, doctor, "10:00");

        // Doctor busy until 10:35, laser room until 11:00.
        assertThat(times(consultation)).contains("10:45").doesNotContain("10:30");
        assertThat(times(laser)).contains("11:00").doesNotContain("10:45");
    }

    @Test
    void deviceIsUsedOnlyInItsHomeRoomAndOnlyOnce() {
        nurseWorksToo();
        insertRoom("Druga laser soba", "laser");
        confirmed(ana, laser, nurse, "10:00");
        assertThat(times(laser)).doesNotContain("10:00");

        jdbc.sql("INSERT INTO device (name, device_type) VALUES ('Prenosivi laser', 'laser')").update();
        assertThat(times(laser)).contains("10:00");
    }

    @Test
    void absencesAndClosuresRemoveSlots() {
        jdbc.sql("INSERT INTO absence (staff_id, starts_at, ends_at) VALUES (?, CAST(? AS timestamptz), CAST(? AS timestamptz))")
                .params(doctor, at("10:00").toString(), at("11:00").toString()).update();
        assertThat(times(consultation)).containsExactly("09:00", "09:15", "11:00", "11:15");

        jdbc.sql("INSERT INTO closure (first_day, last_day, reason) VALUES (?, ?, 'Praznik')")
                .params(MONDAY, MONDAY).update();
        assertThat(times(consultation)).isEmpty();
    }

    @Test
    void workingTimesShowWhoWorksWhenWithoutAbsences() {
        jdbc.sql("INSERT INTO absence (staff_id, starts_at, ends_at) VALUES (?, CAST(? AS timestamptz), CAST(? AS timestamptz))")
                .params(doctor, at("10:00").toString(), at("11:00").toString()).update();
        String path = "/api/working-times?from=%s&to=%s".formatted(MONDAY, MONDAY);

        // Reception performs no treatment, so it has no column; the nurse has one, but no hours yet.
        assertThat(get(path, loggedIn("sestra"))).hasStatusOk().bodyJson().isStrictlyEqualTo("""
                [{"staffId": %d, "staffName": "Test doktor", "periods": [
                    {"startsAt": "%s", "endsAt": "%s"}, {"startsAt": "%s", "endsAt": "%s"}]},
                 {"staffId": %d, "staffName": "Test sestra", "periods": []}]"""
                .formatted(doctor, at("09:00"), at("10:00"), at("11:00"), at("12:00"), nurse));
    }

    @Test
    void ownSlotCountsAsFreeWhenMoving() {
        long id = confirmed(ana, consultation, doctor, "10:00");
        String path = "/api/availability?treatmentId=%d&from=%s&to=%s".formatted(consultation, MONDAY, MONDAY);

        assertThat(body(get(path, reception))).doesNotContain(at("10:15").toString());
        assertThat(body(get(path + "&movingAppointmentId=" + id, reception))).contains(at("10:15").toString());
    }

    @Test
    void inactiveStaffAndRoomsAreNotOffered() {
        jdbc.sql("UPDATE room SET active = false WHERE room_type = 'ordinacija'").update();
        assertThat(times(consultation)).isEmpty();

        jdbc.sql("UPDATE staff SET active = false WHERE id = ?").param(doctor).update();
        assertThat(times(laser)).isEmpty();
    }

    @Test
    void workingHoursFollowTheClinicClockAcrossSummerTime() {
        // A Monday in winter time and one in summer time of the same year.
        int year = MONDAY.getYear() + 1;
        for (LocalDate day : List.of(LocalDate.of(year, 1, 11), LocalDate.of(year, 7, 5))) {
            LocalDate monday = day.with(java.time.temporal.TemporalAdjusters.nextOrSame(java.time.DayOfWeek.MONDAY));
            List<String> starts = JsonPath.read(body(get("/api/availability?treatmentId=%d&from=%s&to=%s"
                    .formatted(consultation, monday, monday), reception)), "$[*].startsAt");
            assertThat(Instant.parse(starts.getFirst()).atZone(ClinicTime.ZONE).toLocalTime()).hasToString("09:00");
        }
    }

    @Test
    void lapsedHoldsDoNotHideTheSlot() {
        hold(ana, consultation, doctor, "10:00");
        assertThat(times(consultation)).doesNotContain("10:00");

        jdbc.sql("UPDATE appointment SET expires_at = now()").update();
        assertThat(times(consultation)).contains("10:00");
    }

    @Test
    void longRangesAreRefusedAndOnlyBookersMayAsk() {
        assertThat(get("/api/availability?treatmentId=1&from=%s&to=%s".formatted(MONDAY, MONDAY.plusDays(31)),
                reception)).hasStatus(400);
        MockHttpSession nurseSession = loggedIn("sestra");
        assertThat(get("/api/availability?treatmentId=1&from=%s&to=%s".formatted(MONDAY, MONDAY), nurseSession))
                .hasStatus(403);
    }

    private List<String> times(long treatment) {
        var result = get("/api/availability?treatmentId=%d&from=%s&to=%s".formatted(treatment, MONDAY, MONDAY),
                reception);
        assertThat(result).hasStatusOk();
        List<String> starts = JsonPath.read(body(result), "$[*].startsAt");
        return starts.stream().map(s -> Instant.parse(s).atZone(ClinicTime.ZONE).toLocalTime().toString())
                .distinct().toList();
    }
}
