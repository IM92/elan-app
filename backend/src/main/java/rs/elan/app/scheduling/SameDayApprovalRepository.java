package rs.elan.app.scheduling;

import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface SameDayApprovalRepository extends JpaRepository<SameDayApproval, Long> {

    Optional<SameDayApproval> findByClientIdAndTreatmentIdAndDay(long clientId, long treatmentId, LocalDate day);
}
