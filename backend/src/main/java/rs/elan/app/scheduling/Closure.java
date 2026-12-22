package rs.elan.app.scheduling;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.LocalDate;

/** Whole days on which the clinic is closed, both ends included. */
@Entity
class Closure {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private LocalDate firstDay;

    private LocalDate lastDay;

    private String reason;

    protected Closure() {
    }

    Closure(LocalDate firstDay, LocalDate lastDay, String reason) {
        this.firstDay = firstDay;
        this.lastDay = lastDay;
        this.reason = reason;
    }

    boolean covers(LocalDate day) {
        return !day.isBefore(firstDay) && !day.isAfter(lastDay);
    }

    Long getId() {
        return id;
    }

    LocalDate getFirstDay() {
        return firstDay;
    }

    LocalDate getLastDay() {
        return lastDay;
    }

    String getReason() {
        return reason;
    }
}
