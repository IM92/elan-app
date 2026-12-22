package rs.elan.app.scheduling;

import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import rs.elan.app.IntegrationTest;
import rs.elan.app.common.ClinicTime;

/** A small clinic: one doctor working Mondays 9 to 12, one nurse, one consultation room, one laser room. */
public abstract class SchedulingTest extends IntegrationTest {

    /** A Monday far enough ahead that every slot is in the future. */
    protected static final LocalDate MONDAY = LocalDate.now(ClinicTime.ZONE).plusDays(7)
            .with(TemporalAdjusters.next(DayOfWeek.MONDAY));

    protected long doctor;
    protected long nurse;
    protected long ana;
    protected long mila;
    /** 30 minutes, room buffer 15, staff buffer 5; doctor, room type "ordinacija". */
    protected long consultation;
    /** 30 minutes, room buffer 30, staff buffer 5; doctor or nurse, room type "laser", device type "laser". */
    protected long laser;
    protected MockHttpSession reception;

    @BeforeEach
    void setUpClinic() {
        doctor = insertStaff("doktor", "DOCTOR");
        nurse = insertStaff("sestra", "NURSE");
        insertStaff("recepcija", "RECEPTION");
        reception = loggedIn("recepcija");
        jdbc.sql("INSERT INTO working_hours (staff_id, day_of_week, starts_at, ends_at) VALUES (?, 'MONDAY', '09:00', '12:00')")
                .param(doctor).update();
        ana = insertClient("Ana");
        mila = insertClient("Mila");
        insertRoom("Ordinacija 1", "ordinacija");
        long laserRoom = insertRoom("Laser soba", "laser");
        jdbc.sql("INSERT INTO device (name, device_type, home_room_id) VALUES ('Laser 1', 'laser', ?)")
                .param(laserRoom).update();
        consultation = insertTreatment("Konsultacija", 15, "ordinacija", null, "DOCTOR");
        jdbc.sql("UPDATE treatment SET consultation = true WHERE id = ?").param(consultation).update();
        laser = insertTreatment("Laser", 30, "laser", "laser", "DOCTOR", "NURSE");
    }

    protected static Instant at(String time) {
        return MONDAY.atTime(LocalTime.parse(time)).atZone(ClinicTime.ZONE).toInstant();
    }

    protected long insertClient(String firstName) {
        return jdbc.sql("INSERT INTO client (first_name, last_name) VALUES (?, 'Test') RETURNING id")
                .param(firstName).query(Long.class).single();
    }

    protected long insertRoom(String name, String type) {
        return jdbc.sql("INSERT INTO room (name, room_type) VALUES (?, ?) RETURNING id")
                .params(name, type).query(Long.class).single();
    }

    protected long insertTreatment(String name, int bufferMin, String roomType, String deviceType, String... roles) {
        long id = jdbc.sql("""
                        INSERT INTO treatment (name, duration_min, buffer_min, room_type, device_type)
                        VALUES (:name, 30, :buffer, :room, :device) RETURNING id""")
                .param("name", name).param("buffer", bufferMin).param("room", roomType).param("device", deviceType)
                .query(Long.class).single();
        for (String role : roles) {
            jdbc.sql("INSERT INTO treatment_role VALUES (?, ?)").params(id, role).update();
        }
        return id;
    }

    /** Gives the nurse the doctor's hours. */
    protected void nurseWorksToo() {
        jdbc.sql("""
                INSERT INTO working_hours (staff_id, day_of_week, starts_at, ends_at)
                SELECT ?, day_of_week, starts_at, ends_at FROM working_hours""").param(nurse).update();
    }

    protected MvcTestResult hold(long client, long treatment, long staff, String time) {
        return send(HttpMethod.POST, "/api/appointments", """
                {"clientId": %d, "treatmentId": %d, "staffId": %d, "startsAt": "%s", "source": "PHONE"}"""
                .formatted(client, treatment, staff, at(time)), reception);
    }

    protected long confirmed(long client, long treatment, long staff, String time) {
        MvcTestResult held = hold(client, treatment, staff, time);
        if (held.getResponse().getStatus() != 201) {
            throw new AssertionError("Could not hold the slot: " + body(held));
        }
        long id = ((Number) JsonPath.read(body(held), "$.id")).longValue();
        if (action(id, "confirm").getResponse().getStatus() != 200) {
            throw new AssertionError("Could not confirm " + id);
        }
        return id;
    }

    protected MvcTestResult action(long id, String action) {
        return send(HttpMethod.POST, "/api/appointments/" + id + "/" + action, "", reception);
    }

    /** Moves an appointment and its deadline in time without going through the rules. */
    protected void shift(long id, String interval) {
        jdbc.sql("""
                UPDATE appointment SET starts_at = starts_at + i, ends_at = ends_at + i,
                    blocked_until = blocked_until + i, staff_blocked_until = staff_blocked_until + i
                FROM (SELECT CAST(? AS interval) AS i) AS shift WHERE id = ?""").params(interval, id).update();
    }

    protected String statusOf(long id) {
        return jdbc.sql("SELECT status FROM appointment WHERE id = ?").param(id).query(String.class).single();
    }

    protected static String body(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        } catch (UnsupportedEncodingException e) {
            throw new AssertionError(e);
        }
    }

    protected static String code(MvcTestResult result) {
        return JsonPath.read(body(result), "$.code");
    }
}
