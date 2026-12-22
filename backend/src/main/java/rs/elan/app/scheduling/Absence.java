package rs.elan.app.scheduling;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;

/** Time in which a person does not work although the weekly hours say so. */
@Entity
class Absence {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long staffId;

    private Instant startsAt;

    private Instant endsAt;

    protected Absence() {
    }

    Absence(Long staffId, Instant startsAt, Instant endsAt) {
        this.staffId = staffId;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
    }

    Interval interval() {
        return new Interval(startsAt, endsAt);
    }

    Long getId() {
        return id;
    }

    Long getStaffId() {
        return staffId;
    }

    Instant getStartsAt() {
        return startsAt;
    }

    Instant getEndsAt() {
        return endsAt;
    }
}
