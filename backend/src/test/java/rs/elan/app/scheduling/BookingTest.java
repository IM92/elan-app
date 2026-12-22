package rs.elan.app.scheduling;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jayway.jsonpath.JsonPath;
import java.sql.Connection;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

class BookingTest extends SchedulingTest {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private HoldExpiryJob expiryJob;

    @Test
    void holdKeepsTheSlotForTenMinutesAndSetsBothBuffers() {
        MvcTestResult result = hold(ana, laser, doctor, "10:00");

        assertThat(result).hasStatus(201).bodyJson().isLenientlyEqualTo("""
                {"status": "HELD", "clientName": "Ana Test", "roomName": "Laser soba", "deviceName": "Laser 1",
                 "endsAt": "%s", "staffBlockedUntil": "%s", "blockedUntil": "%s"}"""
                .formatted(at("10:30"), at("10:35"), at("11:00")));
        assertThat(Instant.parse(JsonPath.read(body(result), "$.expiresAt")))
                .isBetween(Instant.now().plusSeconds(570), Instant.now().plusSeconds(601));
        assertThat(code(hold(mila, laser, doctor, "10:00"))).isEqualTo("slot-taken");
    }

    @Test
    void simultaneousBookingsOfOneSlotGiveOneSuccessAndClearRefusals() throws Exception {
        List<Callable<MvcTestResult>> attempts = Stream.generate(
                () -> (Callable<MvcTestResult>) () -> hold(ana, consultation, doctor, "10:00")).limit(8).toList();
        List<MvcTestResult> results;
        try (var executor = Executors.newFixedThreadPool(8)) {
            results = executor.invokeAll(attempts).stream().map(future -> {
                try {
                    return future.get();
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
            }).toList();
        }

        assertThat(results).filteredOn(r -> r.getResponse().getStatus() == 201).hasSize(1);
        assertThat(results).filteredOn(r -> r.getResponse().getStatus() == 409).hasSize(7)
                .allSatisfy(r -> assertThat(code(r)).isEqualTo("slot-taken"));
    }

    /** Someone writing past the application's own check still cannot double book, and the user gets a clear message. */
    @Test
    void databaseConstraintIsTheLastWordAndBecomesAConflict() throws Exception {
        try (Connection other = dataSource.getConnection(); var executor = Executors.newSingleThreadExecutor()) {
            other.setAutoCommit(false);
            try (var insert = other.prepareStatement(INSERT_APPOINTMENT.formatted(at("10:00"), at("10:30"),
                    at("10:45"), at("10:35")))) {
                insert.executeUpdate();
            }
            // Not committed yet, so the application's check cannot see it.
            var attempt = executor.submit(() -> hold(mila, consultation, doctor, "10:00"));
            assertThatThrownBy(() -> attempt.get(1, TimeUnit.SECONDS))
                    .isInstanceOf(java.util.concurrent.TimeoutException.class);
            other.commit();

            assertThat(attempt.get()).hasStatus(409).bodyJson().extractingPath("detail")
                    .isEqualTo("Termin više nije slobodan. Izaberite drugi.");
        }
    }

    private static final String INSERT_APPOINTMENT = """
            INSERT INTO appointment (client_id, treatment_id, staff_id, room_id, starts_at, ends_at, blocked_until,
                staff_blocked_until, status, source, created_by)
            VALUES (1, 1, 1, 1, '%s', '%s', '%s', '%s', 'CONFIRMED', 'PHONE', 1)""";

    @ParameterizedTest
    @ValueSource(strings = {"HELD", "CONFIRMED", "CHECKED_IN", "COMPLETED"})
    void databaseRefusesOverlapsPerRoomDeviceAndPerson(String status) {
        long second = insertRoom("Rezervna", "laser");
        insertOverlapBase(status);

        // Same room only; same device only; same person only.
        assertThatThrownBy(() -> insert(nurse, 1, null)).hasMessageContaining("appointment_room_excl");
        assertThatThrownBy(() -> insert(nurse, second, 1L)).hasMessageContaining("appointment_device_excl");
        assertThatThrownBy(() -> insert(doctor, second, null)).hasMessageContaining("appointment_staff_excl")
                .isInstanceOf(DataIntegrityViolationException.class);
        insert(nurse, second, null);
    }

    @ParameterizedTest
    @ValueSource(strings = {"CANCELLED", "NO_SHOW", "EXPIRED"})
    void endedAppointmentsBlockNothing(String status) {
        insertOverlapBase(status);

        insert(doctor, 1, 1L);
    }

    @Test
    void theReceptionFindsOnlyThisClientsAppointmentsLatestFirst() {
        long early = confirmed(ana, consultation, doctor, "09:00");
        confirmed(mila, consultation, doctor, "10:00");
        action(early, "cancel");
        long late = confirmed(ana, consultation, doctor, "11:00");
        String path = "/api/clients/" + ana + "/appointments";

        assertThat(get(path, reception)).hasStatusOk().bodyJson().extractingPath("$[*].id")
                .isEqualTo(List.of((int) late, (int) early));
        assertThat(get(path, loggedIn("doktor"))).hasStatus(403);
        assertThat(get("/api/clients/9999/appointments", reception)).hasStatus(404);
    }

    @Test
    void confirmedHoldStaysAndLapsedHoldIsRefusedAndMarkedExpired() {
        long confirmed = confirmed(ana, consultation, doctor, "09:00");
        long lapsed = ((Number) JsonPath.read(body(hold(mila, consultation, doctor, "10:00")), "$.id")).longValue();
        jdbc.sql("UPDATE appointment SET expires_at = now() WHERE id = ?").param(lapsed).update();

        assertThat(code(action(lapsed, "confirm"))).isEqualTo("hold-expired");

        assertThat(statusOf(confirmed)).isEqualTo("CONFIRMED");
        assertThat(statusOf(lapsed)).isEqualTo("EXPIRED");
    }

    @Test
    void lapsedHoldGivesWayToTheNextBookingWithoutWaitingForTheJob() {
        hold(ana, consultation, doctor, "10:00");
        jdbc.sql("UPDATE appointment SET expires_at = now()").update();

        assertThat(hold(mila, consultation, doctor, "10:00")).hasStatus(201);
    }

    @Test
    void jobExpiresOnlyLapsedHoldsAndAuditsThemAsTheSystem() {
        hold(ana, consultation, doctor, "09:00");
        hold(mila, consultation, doctor, "10:00");
        jdbc.sql("UPDATE appointment SET expires_at = now() WHERE client_id = ?").param(ana).update();

        expiryJob.expireHolds();

        assertThat(jdbc.sql("SELECT status FROM appointment ORDER BY id").query(String.class).list())
                .containsExactly("EXPIRED", "HELD");
        assertThat(jdbc.sql("""
                SELECT count(*) FROM audit_log WHERE entity_type = 'APPOINTMENT' AND actor_id IS NULL
                    AND changes -> 'status' ->> 'to' = 'EXPIRED'""").query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void treatmentThatNeedsAConsultationWaitsUntilOneIsCompleted() {
        jdbc.sql("UPDATE treatment SET requires_prior_consultation = true WHERE id = ?").param(laser).update();
        long visit = confirmed(ana, consultation, doctor, "09:00");

        assertThat(code(hold(ana, laser, doctor, "11:00"))).isEqualTo("consultation-required");

        shift(visit, "-14 days");
        jdbc.sql("UPDATE appointment SET status = 'COMPLETED' WHERE id = ?").param(visit).update();
        assertThat(hold(ana, laser, doctor, "11:00")).hasStatus(201);
        // Someone else's consultation does not count.
        assertThat(code(hold(mila, laser, doctor, "09:00"))).isEqualTo("consultation-required");
    }

    @Test
    void secondTreatmentOnOneDayNeedsADoctorsApprovalForThatTreatment() {
        confirmed(ana, consultation, doctor, "09:00");
        assertThat(code(hold(ana, laser, doctor, "10:00"))).isEqualTo("same-day-approval-required");

        String approval = """
                {"clientId": %d, "treatmentId": %d, "day": "%s"}""".formatted(ana, laser, MONDAY);
        assertThat(send(HttpMethod.POST, "/api/same-day-approvals", approval, reception)).hasStatus(403);
        MockHttpSession doctorSession = loggedIn("doktor");
        assertThat(send(HttpMethod.POST, "/api/same-day-approvals", approval, doctorSession)).hasStatusOk()
                .bodyJson().extractingPath("approvedBy").isEqualTo((int) doctor);
        send(HttpMethod.POST, "/api/same-day-approvals", approval, doctorSession);

        assertThat(hold(ana, laser, doctor, "10:00")).hasStatus(201);
        assertThat(code(hold(ana, consultation, doctor, "11:00"))).isEqualTo("same-day-approval-required");
        assertThat(jdbc.sql("SELECT count(*) FROM audit_log WHERE entity_type = 'SAME_DAY_APPROVAL' AND actor_id = ?")
                .param(doctor).query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void movingOntoAnotherAppointmentsDayNeedsApprovalToo() {
        jdbc.sql("INSERT INTO working_hours (staff_id, day_of_week, starts_at, ends_at) VALUES (?, 'TUESDAY', '09:00', '12:00')")
                .param(doctor).update();
        confirmed(ana, consultation, doctor, "09:00");
        long other = confirmed(mila, laser, doctor, "10:00");
        shift(other, "1 day");
        jdbc.sql("UPDATE appointment SET client_id = ? WHERE id = ?").params(ana, other).update();

        assertThat(code(move(other, doctor, "10:00", versionOf(other)))).isEqualTo("same-day-approval-required");
    }

    @Test
    void moveKeepsTheStatusRecalculatesTimesAndAuditsOldAndNew() {
        long id = confirmed(ana, laser, doctor, "09:00");

        // Overlaps its own old time, which must not count.
        assertThat(move(id, doctor, "09:15", versionOf(id))).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"status": "CONFIRMED", "startsAt": "%s", "blockedUntil": "%s"}"""
                .formatted(at("09:15"), at("10:15")));
        assertThat(jdbc.sql("""
                SELECT changes -> 'startsAt' ->> 'from' FROM audit_log
                WHERE entity_type = 'APPOINTMENT' ORDER BY id DESC LIMIT 1""").query(String.class).single())
                .isEqualTo(at("09:00").toString());
        assertThat(move(id, doctor, "10:00", 0)).hasStatus(409);
    }

    @ParameterizedTest
    @CsvSource({"08:45, slot-taken", "11:30, slot-taken", "13:00, slot-taken"})
    void bookingOutsideWorkingHoursIsRefused(String time, String code) {
        assertThat(code(hold(ana, consultation, doctor, time))).isEqualTo(code);
    }

    @Test
    void personWithoutTheRightRoleIsRefused() {
        nurseWorksToo();
        assertThat(code(hold(ana, consultation, nurse, "10:00"))).isEqualTo("slot-taken");
        assertThat(hold(ana, laser, nurse, "10:00")).hasStatus(201);
    }

    @Test
    void pastSlotsAreRefused() {
        assertThat(send(HttpMethod.POST, "/api/appointments", """
                {"clientId": %d, "treatmentId": %d, "staffId": %d, "startsAt": "2020-01-06T09:00:00Z",
                 "source": "PHONE"}""".formatted(ana, consultation, doctor), reception))
                .hasStatus(409).bodyJson().extractingPath("code").isEqualTo("slot-in-past");
    }

    @Test
    void finishingEarlyStartsTheCleaningTimeAtTheRealEnd() {
        long id = checkedInStartedMinutesAgo(10);

        assertThat(action(id, "complete")).hasStatusOk();

        // Room buffer 30, staff buffer 5, both from now.
        assertThat(minutesFromNow(id, "ends_at")).isBetween(-1L, 0L);
        assertThat(minutesFromNow(id, "blocked_until")).isBetween(29L, 30L);
        assertThat(minutesFromNow(id, "staff_blocked_until")).isBetween(4L, 5L);
    }

    @Test
    void finishingLateNeverRunsIntoTheNextAppointment() {
        long id = checkedInStartedMinutesAgo(60);
        long next = confirmed(mila, laser, doctor, "11:00");
        jdbc.sql("""
                UPDATE appointment SET starts_at = now() + interval '10 min', ends_at = now() + interval '40 min',
                    blocked_until = now() + interval '70 min', staff_blocked_until = now() + interval '45 min'
                WHERE id = ?""").param(next).update();

        assertThat(action(id, "complete")).hasStatusOk();

        assertThat(minutesFromNow(id, "blocked_until")).isBetween(9L, 10L);
        assertThat(minutesFromNow(id, "staff_blocked_until")).isBetween(4L, 5L);
    }

    @Test
    void statusesFollowTheirOrder() {
        long id = confirmed(ana, consultation, doctor, "10:00");

        assertThat(code(action(id, "complete"))).isEqualTo("appointment-status");
        assertThat(code(action(id, "no-show"))).isEqualTo("not-started");
        assertThat(action(id, "check-in")).hasStatusOk();
        assertThat(code(action(id, "confirm"))).isEqualTo("appointment-status");
        assertThat(action(id, "cancel")).hasStatusOk();
        assertThat(code(action(id, "check-in"))).isEqualTo("appointment-status");
        assertThat(hold(mila, consultation, doctor, "10:00")).hasStatus(201);
    }

    @Test
    void noShowIsPossibleOnceTheAppointmentHasStarted() {
        long id = confirmed(ana, consultation, doctor, "10:00");
        shift(id, "-30 days");

        assertThat(action(id, "no-show")).hasStatusOk().bodyJson().extractingPath("status").isEqualTo("NO_SHOW");
    }

    @Test
    void everyoneSeesTheCalendarButOnlyReceptionAndAdminsBook() {
        long id = confirmed(ana, consultation, doctor, "10:00");
        MockHttpSession nurseSession = loggedIn("sestra");

        assertThat(get("/api/appointments?from=%s&to=%s".formatted(MONDAY, MONDAY), nurseSession)).hasStatusOk()
                .bodyJson().extractingPath("[*].clientName").asArray().containsExactly("Ana Test");
        for (String action : List.of("confirm", "check-in", "cancel", "no-show")) {
            assertThat(send(HttpMethod.POST, "/api/appointments/" + id + "/" + action, "", nurseSession))
                    .hasStatus(403);
        }
        assertThat(send(HttpMethod.PUT, "/api/appointments/" + id + "/slot",
                "{\"staffId\": 1, \"startsAt\": \"%s\", \"version\": 1}".formatted(at("11:00")), nurseSession))
                .hasStatus(403);
        assertThat(send(HttpMethod.POST, "/api/appointments", """
                {"clientId": 1, "treatmentId": 1, "staffId": 1, "startsAt": "%s", "source": "PHONE"}"""
                .formatted(at("11:00")), nurseSession)).hasStatus(403);
    }

    private MvcTestResult move(long id, long staff, String time, long version) {
        return send(HttpMethod.PUT, "/api/appointments/" + id + "/slot",
                "{\"staffId\": %d, \"startsAt\": \"%s\", \"version\": %d}".formatted(staff, at(time), version),
                reception);
    }

    private long versionOf(long id) {
        return jdbc.sql("SELECT version FROM appointment WHERE id = ?").param(id).query(Long.class).single();
    }

    /** A laser visit with the doctor that is under way. */
    private long checkedInStartedMinutesAgo(int minutes) {
        long id = confirmed(ana, laser, doctor, "09:00");
        action(id, "check-in");
        jdbc.sql("""
                UPDATE appointment SET starts_at = s, ends_at = s + interval '30 min',
                    blocked_until = s + interval '60 min', staff_blocked_until = s + interval '35 min'
                FROM (SELECT now() - CAST(? AS interval) AS s) AS start WHERE id = ?""")
                .params(minutes + " minutes", id).update();
        return id;
    }

    private long minutesFromNow(long id, String column) {
        return jdbc.sql("SELECT floor(extract(epoch FROM " + column + " - now()) / 60) FROM appointment WHERE id = ?")
                .param(id).query(Long.class).single();
    }

    /** Doctor, consultation room and laser device from 10:00 to 11:00. */
    private void insertOverlapBase(String status) {
        insert(doctor, 1, 1L);
        jdbc.sql("UPDATE appointment SET status = CAST(:s AS varchar), "
                + "expires_at = CASE WHEN CAST(:s AS varchar) = 'HELD' THEN now() + interval '10 min' END")
                .param("s", status).update();
    }

    private void insert(long staff, long room, Long device) {
        jdbc.sql("""
                INSERT INTO appointment (client_id, treatment_id, staff_id, room_id, device_id, starts_at, ends_at,
                    blocked_until, staff_blocked_until, status, source, created_by)
                VALUES (1, 1, :staff, :room, :device, now(), now() + interval '1 h', now() + interval '1 h',
                    now() + interval '1 h', 'CONFIRMED', 'PHONE', 1)""")
                .param("staff", staff).param("room", room).param("device", device, java.sql.Types.BIGINT).update();
    }
}
