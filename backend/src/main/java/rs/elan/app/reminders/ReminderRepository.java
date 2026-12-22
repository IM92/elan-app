package rs.elan.app.reminders;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.jpa.repository.Query;
import rs.elan.app.scheduling.Appointment;

interface ReminderRepository extends JpaRepository<Reminder, Long> {

    /** Confirmed appointments of clients who agreed to reminders, can be reached and were not reminded yet. */
    @Query("""
            SELECT a FROM Appointment a JOIN FETCH a.client c
            WHERE a.status = CONFIRMED AND a.startsAt > :after AND a.startsAt <= :until
              AND c.reminderConsentAt IS NOT NULL AND (c.phone IS NOT NULL OR c.email IS NOT NULL)
              AND NOT EXISTS (SELECT r FROM Reminder r
                  WHERE r.appointmentId = a.id AND r.kind = :kind AND r.startsAt = a.startsAt
                    AND (r.status <> RETRY OR r.lastAttemptAt > :retryBefore))
            ORDER BY a.startsAt, a.id""")
    List<Appointment> findDue(Reminder.Kind kind, Instant after, Instant until, Instant retryBefore);

    @Query("""
            SELECT count(a) > 0 FROM Appointment a
            WHERE a.client.id = :clientId AND a.startsAt < :before
              AND a.status IN (CONFIRMED, CHECKED_IN, COMPLETED)""")
    boolean hasVisitBefore(long clientId, Instant before);

    /**
     * Takes a reminder for sending. Returns 0 when somebody else has it, or when the appointment has been
     * cancelled or moved in the meantime.
     */
    @Modifying
    @NativeQuery("""
            INSERT INTO reminder (appointment_id, kind, starts_at, status, attempts, last_attempt_at)
            SELECT a.id, CAST(:kind AS varchar), a.starts_at, 'SENDING', 1, CAST(:now AS timestamptz)
            FROM appointment a
            WHERE a.id = :appointmentId AND a.starts_at = :startsAt AND a.status = 'CONFIRMED'
            ON CONFLICT (appointment_id, kind, starts_at) DO UPDATE
            SET status = 'SENDING', attempts = reminder.attempts + 1, last_attempt_at = excluded.last_attempt_at
            WHERE reminder.status = 'RETRY' AND reminder.last_attempt_at <= :retryBefore""")
    int claim(long appointmentId, String kind, Instant startsAt, Instant now, Instant retryBefore);

    Optional<Reminder> findByAppointmentIdAndKindAndStartsAt(long appointmentId, Reminder.Kind kind,
            Instant startsAt);

    List<Reminder> findAllByStatusAndLastAttemptAtBefore(Reminder.Status status, Instant before);

    @Query("SELECT a FROM Appointment a JOIN FETCH a.client WHERE a.id = :id")
    Optional<Appointment> findAppointment(long id);

    @Query("""
            SELECT r FROM Reminder r, Appointment a
            WHERE a.id = :appointmentId AND r.appointmentId = a.id AND r.startsAt = a.startsAt ORDER BY r.id""")
    List<Reminder> findForCurrentTime(long appointmentId);
}
