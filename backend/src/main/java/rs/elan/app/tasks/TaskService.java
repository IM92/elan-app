package rs.elan.app.tasks;

import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rs.elan.app.common.ApiException;
import rs.elan.app.staff.Role;
import rs.elan.app.staff.Staff;
import rs.elan.app.staff.StaffDirectory;

@Service
@Transactional
class TaskService {

    private final TaskRepository repository;
    private final StaffDirectory staff;
    private final Clock clock;

    TaskService(TaskRepository repository, StaffDirectory staff, Clock clock) {
        this.repository = repository;
        this.staff = staff;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    List<Task> list(boolean done, long personId) {
        Staff person = staff.get(personId);
        List<Task> tasks = done ? repository.findTop100ByDoneAtIsNotNullOrderByDoneAtDesc() : repository.findOpen();
        return tasks.stream().filter(task -> task.isVisibleTo(person)).toList();
    }

    @Transactional(readOnly = true)
    List<Staff> assignees() {
        return staff.activeWithAnyRole(EnumSet.allOf(Role.class));
    }

    Task create(String title, String note, Long assignedTo, Role assignedRole, LocalDate dueOn, long personId) {
        return repository.save(new Task(details(title, note, assignedTo, assignedRole, dueOn, null),
                staff.get(personId), clock.instant()));
    }

    Task update(long id, String title, String note, Long assignedTo, Role assignedRole, LocalDate dueOn, long version,
            long personId) {
        Task task = findManaged(id, personId);
        if (task.getVersion() != version) {
            throw new ObjectOptimisticLockingFailureException(Task.class, id);
        }
        task.update(details(title, note, assignedTo, assignedRole, dueOn, task.getAssignedTo()));
        repository.flush();
        return task;
    }

    /** Finishing a finished task keeps the name of whoever was first. */
    Task finish(long id, long personId) {
        Task task = findVisible(id, personId);
        if (task.getDoneAt() == null) {
            task.finish(staff.get(personId), clock.instant());
            repository.flush();
        }
        return task;
    }

    Task reopen(long id, long personId) {
        Task task = findVisible(id, personId);
        task.reopen();
        repository.flush();
        return task;
    }

    void delete(long id, long personId) {
        repository.delete(findManaged(id, personId));
    }

    private Task.Details details(String title, String note, Long assignedTo, Role assignedRole, LocalDate dueOn,
            Staff current) {
        if (assignedTo != null && assignedRole != null) {
            throw ApiException.invalidField("assignedRole", "validation.assignee");
        }
        Staff person = assignedTo == null ? null : staff.get(assignedTo);
        boolean unchanged = person != null && current != null && person.getId().equals(current.getId());
        if (person != null && !person.isActive() && !unchanged) {
            throw ApiException.conflict("error.inactive");
        }
        return new Task.Details(title, note, person, assignedRole, dueOn);
    }

    /** A task that somebody may not see does not exist for them. */
    private Task findVisible(long id, long personId) {
        Staff person = staff.get(personId);
        return repository.findById(id).filter(task -> task.isVisibleTo(person)).orElseThrow(ApiException::notFound);
    }

    private Task findManaged(long id, long personId) {
        Task task = findVisible(id, personId);
        if (!task.isManagedBy(staff.get(personId))) {
            throw ApiException.forbidden();
        }
        return task;
    }
}
