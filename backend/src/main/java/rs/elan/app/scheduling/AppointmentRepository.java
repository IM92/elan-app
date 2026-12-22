package rs.elan.app.scheduling;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.jpa.repository.Query;

interface AppointmentRepository extends JpaRepository<Appointment, Long> {

    /**
     * Makes bookings and status changes run one after another until the transaction ends, so that each
     * one checks the rules against what the previous one saved.
     */
    @NativeQuery("SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtext('appointments'))) AS locked")
    int lockChanges();

    @EntityGraph(attributePaths = {"client", "treatment", "staff", "room", "device"})
    List<Appointment> findAllByStartsAtLessThanAndEndsAtGreaterThanOrderByStartsAt(Instant to, Instant from);

    /** Everything that keeps a person, room or device busy in the period. Lapsed holds do not. */
    @Query("""
            SELECT a FROM Appointment a
            WHERE a.status IN :statuses AND NOT (a.status = HELD AND a.expiresAt <= :now)
              AND a.startsAt < :to AND (a.blockedUntil > :from OR a.staffBlockedUntil > :from)""")
    List<Appointment> findBusy(Collection<AppointmentStatus> statuses, Instant from, Instant to, Instant now);

    @Query("""
            SELECT count(a) > 0 FROM Appointment a
            WHERE a.client.id = :clientId AND a.id <> :exceptId AND a.status IN :statuses
              AND a.startsAt >= :from AND a.startsAt < :to""")
    boolean clientHasAnother(long clientId, long exceptId, Collection<AppointmentStatus> statuses, Instant from,
            Instant to);

    @Query("""
            SELECT count(a) > 0 FROM Appointment a
            WHERE a.client.id = :clientId AND a.status = COMPLETED AND a.treatment.consultation""")
    boolean hadConsultation(long clientId);

    @EntityGraph(attributePaths = {"client", "treatment", "staff", "room", "device"})
    List<Appointment> findAllByClientIdAndStatusInAndStartsAtAfterOrderByStartsAt(long clientId,
            Collection<AppointmentStatus> statuses, Instant after);

    @EntityGraph(attributePaths = {"client", "treatment", "staff", "room", "device"})
    List<Appointment> findAllByClientIdAndStatusNotOrderByStartsAtDesc(long clientId, AppointmentStatus status);

    @EntityGraph(attributePaths = {"client", "treatment", "staff", "room", "device"})
    List<Appointment> findAllByStatusAndStartsAtAfterOrderByStartsAt(AppointmentStatus status, Instant after);

    /** Only the audit log knows whether an appointment was confirmed before it was cancelled. */
    @NativeQuery("""
            SELECT count(*) FROM appointment a
            WHERE a.status = 'CANCELLED' AND a.starts_at >= :from AND a.starts_at < :to
              AND EXISTS (SELECT 1 FROM audit_log l WHERE l.entity_type = 'APPOINTMENT' AND l.entity_id = a.id
                  AND l.changes -> 'status' ->> 'to' = 'CONFIRMED')""")
    int countCancelled(Instant from, Instant to);

    /** What clients booked, moved or cancelled. A booking that the clinic has cancelled since needs no look. */
    @EntityGraph(attributePaths = {"client", "treatment", "staff", "room", "device"})
    @Query("""
            SELECT a FROM Appointment a
            WHERE a.unseen AND a.endsAt > :after
              AND (a.status = CONFIRMED OR a.status = CANCELLED AND a.clientAction = CANCELLED)
            ORDER BY a.startsAt""")
    List<Appointment> findUnseen(Instant after);

    @EntityGraph(attributePaths = {"client", "treatment", "staff", "room", "device"})
    List<Appointment> findAllByInformClientTrueAndEndsAtAfterOrderByStartsAt(Instant after);

    List<Appointment> findAllByStatusAndExpiresAtLessThanEqual(AppointmentStatus status, Instant now);

    @Query("""
            SELECT min(a.startsAt) FROM Appointment a
            WHERE a.id <> :#{#current.id} AND a.status IN :statuses AND a.startsAt >= :#{#current.startsAt}
              AND (a.room = :#{#current.room} OR a.device = :#{#current.device})""")
    Optional<Instant> nextStartInRoomOrDevice(Appointment current, Collection<AppointmentStatus> statuses);

    @Query("""
            SELECT min(a.startsAt) FROM Appointment a
            WHERE a.id <> :#{#current.id} AND a.status IN :statuses AND a.startsAt >= :#{#current.startsAt}
              AND a.staff = :#{#current.staff}""")
    Optional<Instant> nextStartForStaff(Appointment current, Collection<AppointmentStatus> statuses);
}
