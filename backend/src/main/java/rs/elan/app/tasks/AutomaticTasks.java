package rs.elan.app.tasks;

import java.time.Clock;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rs.elan.app.staff.Role;

/** For the app itself, when something needs a person. */
@Service
public class AutomaticTasks {

    private final TaskRepository repository;
    private final Clock clock;

    AutomaticTasks(TaskRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public void add(Role role, String title, String note, LocalDate dueOn) {
        repository.save(new Task(new Task.Details(title, note, null, role, dueOn), null, clock.instant()));
    }
}
