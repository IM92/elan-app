package rs.elan.app.tasks;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import rs.elan.app.common.StaffPrincipal;
import rs.elan.app.staff.Role;
import rs.elan.app.staff.Staff;

/** Open to all staff; each person reaches only the tasks that concern them. */
@RestController
@RequestMapping("/api/tasks")
class TaskController {

    record TaskRequest(
            @NotBlank(message = "{validation.required}")
            @Size(max = 200, message = "{validation.too-long}") String title,
            @Size(max = 1000, message = "{validation.too-long}") String note,
            @Schema(description = "One person; with neither this nor a role, the task is for everyone") Long assignedTo,
            Role assignedRole,
            LocalDate dueOn) {

        String cleanNote() {
            return note == null || note.isBlank() ? null : note.strip();
        }
    }

    record UpdateTaskRequest(@NotNull(message = "{validation.required}") @Valid TaskRequest task,
            @NotNull(message = "{validation.required}") Long version) {
    }

    record AssigneeResponse(long id, String name) {
    }

    record TaskResponse(long id, String title,
            @Schema(types = {"string", "null"}) String note,
            @Schema(types = {"integer", "null"}) Long assignedTo,
            @Schema(types = {"string", "null"}) String assignedToName,
            @Schema(types = {"string", "null"}) Role assignedRole,
            @Schema(types = {"string", "null"}, format = "date") LocalDate dueOn,
            @Schema(types = {"integer", "null"}, description = "Null when the app itself asked") Long createdBy,
            @Schema(types = {"string", "null"}) String createdByName,
            @Schema(types = {"string", "null"}) String doneByName,
            @Schema(types = {"string", "null"}) Instant doneAt,
            long version) {

        static TaskResponse of(Task task) {
            return new TaskResponse(task.getId(), task.getTitle(), task.getNote(),
                    task.getAssignedTo() == null ? null : task.getAssignedTo().getId(), name(task.getAssignedTo()),
                    task.getAssignedRole(), task.getDueOn(),
                    task.getCreatedBy() == null ? null : task.getCreatedBy().getId(), name(task.getCreatedBy()),
                    name(task.getDoneBy()), task.getDoneAt(), task.getVersion());
        }

        private static String name(Staff person) {
            return person == null ? null : person.getFullName();
        }
    }

    private final TaskService service;

    TaskController(TaskService service) {
        this.service = service;
    }

    @GetMapping
    List<TaskResponse> tasks(@RequestParam(defaultValue = "false") boolean done,
            @AuthenticationPrincipal StaffPrincipal principal) {
        return service.list(done, principal.id()).stream().map(TaskResponse::of).toList();
    }

    @GetMapping("/assignees")
    List<AssigneeResponse> assignees() {
        return service.assignees().stream()
                .map(person -> new AssigneeResponse(person.getId(), person.getFullName())).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    TaskResponse createTask(@Valid @RequestBody TaskRequest request,
            @AuthenticationPrincipal StaffPrincipal principal) {
        return TaskResponse.of(service.create(request.title().strip(), request.cleanNote(), request.assignedTo(),
                request.assignedRole(), request.dueOn(), principal.id()));
    }

    @PutMapping("/{id}")
    TaskResponse updateTask(@PathVariable long id, @Valid @RequestBody UpdateTaskRequest request,
            @AuthenticationPrincipal StaffPrincipal principal) {
        TaskRequest task = request.task();
        return TaskResponse.of(service.update(id, task.title().strip(), task.cleanNote(), task.assignedTo(),
                task.assignedRole(), task.dueOn(), request.version(), principal.id()));
    }

    @PostMapping("/{id}/done")
    TaskResponse finishTask(@PathVariable long id, @AuthenticationPrincipal StaffPrincipal principal) {
        return TaskResponse.of(service.finish(id, principal.id()));
    }

    @PostMapping("/{id}/reopen")
    TaskResponse reopenTask(@PathVariable long id, @AuthenticationPrincipal StaffPrincipal principal) {
        return TaskResponse.of(service.reopen(id, principal.id()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteTask(@PathVariable long id, @AuthenticationPrincipal StaffPrincipal principal) {
        service.delete(id, principal.id());
    }
}
