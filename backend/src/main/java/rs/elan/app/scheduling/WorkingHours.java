package rs.elan.app.scheduling;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import rs.elan.app.common.ClinicTime;

/** One shift that repeats every week. A person can have several on one day. */
@Entity
class WorkingHours {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long staffId;

    @Enumerated(EnumType.STRING)
    private DayOfWeek dayOfWeek;

    private LocalTime startsAt;

    private LocalTime endsAt;

    protected WorkingHours() {
    }

    WorkingHours(Long staffId, DayOfWeek dayOfWeek, LocalTime startsAt, LocalTime endsAt) {
        this.staffId = staffId;
        this.dayOfWeek = dayOfWeek;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
    }

    Interval on(LocalDate day) {
        return new Interval(day.atTime(startsAt).atZone(ClinicTime.ZONE).toInstant(),
                day.atTime(endsAt).atZone(ClinicTime.ZONE).toInstant());
    }

    Long getStaffId() {
        return staffId;
    }

    DayOfWeek getDayOfWeek() {
        return dayOfWeek;
    }

    LocalTime getStartsAt() {
        return startsAt;
    }

    LocalTime getEndsAt() {
        return endsAt;
    }
}
