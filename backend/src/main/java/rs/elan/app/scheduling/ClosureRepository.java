package rs.elan.app.scheduling;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface ClosureRepository extends JpaRepository<Closure, Long> {

    List<Closure> findAllByOrderByFirstDay();
}
