package rs.elan.app.scheduling;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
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

/** Weekly hours, absences and clinic closures. Everyone can read them; only administrators change them. */
@RestController
@RequestMapping("/api")
class WorkingTimeController {

    /** Clinic wall-clock time. */
    record Shift(
            @NotNull(message = "{validation.required}") DayOfWeek dayOfWeek,
            @NotNull(message = "{validation.required}") LocalTime startsAt,
            @NotNull(message = "{validation.required}") LocalTime endsAt) {
    }

    record WorkingWeek(@NotNull(message = "{validation.required}") List<@NotNull @Valid Shift> shifts) {

        static WorkingWeek of(List<WorkingHours> hours) {
            return new WorkingWeek(hours.stream()
                    .map(h -> new Shift(h.getDayOfWeek(), h.getStartsAt(), h.getEndsAt()))
                    .sorted(Comparator.comparing(Shift::dayOfWeek).thenComparing(Shift::startsAt))
                    .toList());
        }
    }

    record CreateAbsenceRequest(
            @NotNull(message = "{validation.required}") Long staffId,
            @NotNull(message = "{validation.required}") Instant startsAt,
            @NotNull(message = "{validation.required}") Instant endsAt) {
    }

    record AbsenceResponse(long id, long staffId, Instant startsAt, Instant endsAt) {

        static AbsenceResponse of(Absence absence) {
            return new AbsenceResponse(absence.getId(), absence.getStaffId(), absence.getStartsAt(),
                    absence.getEndsAt());
        }
    }

    record CreateClosureRequest(
            @NotNull(message = "{validation.required}") LocalDate firstDay,
            @NotNull(message = "{validation.required}") LocalDate lastDay,
            @NotBlank(message = "{validation.required}")
            @Size(max = 200, message = "{validation.too-long}") String reason) {
    }

    record ClosureResponse(long id, LocalDate firstDay, LocalDate lastDay, String reason) {

        static ClosureResponse of(Closure closure) {
            return new ClosureResponse(closure.getId(), closure.getFirstDay(), closure.getLastDay(),
                    closure.getReason());
        }
    }

    private final WorkingTimeService service;

    WorkingTimeController(WorkingTimeService service) {
        this.service = service;
    }

    @GetMapping("/staff/{staffId}/working-hours")
    WorkingWeek workingHours(@PathVariable long staffId) {
        return WorkingWeek.of(service.workingHours(staffId));
    }

    /** Replaces the whole week. */
    @PutMapping("/staff/{staffId}/working-hours")
    @PreAuthorize("hasRole('ADMIN')")
    WorkingWeek replaceWorkingHours(@PathVariable long staffId, @Valid @RequestBody WorkingWeek week) {
        return WorkingWeek.of(service.replaceWorkingHours(staffId, week.shifts().stream()
                .map(shift -> new WorkingHours(staffId, shift.dayOfWeek(), shift.startsAt(), shift.endsAt()))
                .toList()));
    }

    @GetMapping("/absences")
    List<AbsenceResponse> absences(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        return service.absences(new DateRange(from, to)).stream().map(AbsenceResponse::of).toList();
    }

    @PostMapping("/absences")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    AbsenceResponse createAbsence(@Valid @RequestBody CreateAbsenceRequest request) {
        return AbsenceResponse.of(service.createAbsence(request.staffId(), request.startsAt(), request.endsAt()));
    }

    @DeleteMapping("/absences/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    void deleteAbsence(@PathVariable long id) {
        service.deleteAbsence(id);
    }

    @GetMapping("/closures")
    List<ClosureResponse> closures() {
        return service.closures().stream().map(ClosureResponse::of).toList();
    }

    @PostMapping("/closures")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    ClosureResponse createClosure(@Valid @RequestBody CreateClosureRequest request) {
        return ClosureResponse.of(service.createClosure(request.firstDay(), request.lastDay(),
                request.reason().strip()));
    }

    @DeleteMapping("/closures/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    void deleteClosure(@PathVariable long id) {
        service.deleteClosure(id);
    }
}
