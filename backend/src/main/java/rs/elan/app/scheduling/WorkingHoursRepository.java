package rs.elan.app.scheduling;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface WorkingHoursRepository extends JpaRepository<WorkingHours, Long> {

    List<WorkingHours> findAllByStaffId(long staffId);
}
