package rs.elan.app.reminders;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Duration;
import java.time.Instant;
import rs.elan.app.integrations.ReminderChannel;

/** One reminder of one appointment at one time, whichever channel it went through. */
@Entity
class Reminder {

    enum Kind {
        /** Also covers whoever booked less than a day ahead, as long as it is not almost time. */
        DAY_BEFORE(Duration.ofHours(24), Duration.ofHours(3)),
        FIRST_VISIT(Duration.ofHours(2), Duration.ofHours(1));

        /** How long before the appointment it is due. */
        final Duration ahead;
        /** Closer to the appointment than this it would only confuse. */
        final Duration lastChance;

        Kind(Duration ahead, Duration lastChance) {
            this.ahead = ahead;
            this.lastChance = lastChance;
        }
    }

    /** SENDING is saved before anything is sent, so that a crash can never lead to a second message. */
    enum Status { SENDING, SENT, RETRY, FAILED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private long appointmentId;

    @Enumerated(EnumType.STRING)
    private Kind kind;

    private Instant startsAt;

    @Enumerated(EnumType.STRING)
    private Status status;

    @Enumerated(EnumType.STRING)
    private ReminderChannel.Type channel;

    private int attempts;

    private Instant lastAttemptAt;

    protected Reminder() {
    }

    void sentBy(ReminderChannel.Type channel) {
        status = Status.SENT;
        this.channel = channel;
    }

    void tryAgain() {
        status = Status.RETRY;
    }

    void giveUp() {
        status = Status.FAILED;
    }

    Long getId() {
        return id;
    }

    long getAppointmentId() {
        return appointmentId;
    }

    Kind getKind() {
        return kind;
    }

    Instant getStartsAt() {
        return startsAt;
    }

    Status getStatus() {
        return status;
    }

    ReminderChannel.Type getChannel() {
        return channel;
    }

    int getAttempts() {
        return attempts;
    }

    Instant getLastAttemptAt() {
        return lastAttemptAt;
    }
}
