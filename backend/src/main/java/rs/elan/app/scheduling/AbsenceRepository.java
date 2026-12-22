package rs.elan.app.scheduling;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface AbsenceRepository extends JpaRepository<Absence, Long> {

    /** Everything that overlaps the period. */
    List<Absence> findAllByEndsAtAfterAndStartsAtBeforeOrderByStartsAt(Instant from, Instant to);

    List<Absence> findAllByEndsAtAfter(Instant after);
}
