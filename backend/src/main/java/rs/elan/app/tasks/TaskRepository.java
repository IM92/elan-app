package rs.elan.app.tasks;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface TaskRepository extends JpaRepository<Task, Long> {

    @Query("SELECT t FROM Task t WHERE t.doneAt IS NULL ORDER BY t.dueOn NULLS LAST, t.id")
    List<Task> findOpen();

    List<Task> findTop100ByDoneAtIsNotNullOrderByDoneAtDesc();
}
