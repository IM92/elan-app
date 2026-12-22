package rs.elan.app.scheduling;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface TreatmentRepository extends JpaRepository<Treatment, Long> {

    List<Treatment> findAllByOrderByName();
}
