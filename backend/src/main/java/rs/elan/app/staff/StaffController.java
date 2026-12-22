package rs.elan.app.staff;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/staff")
@PreAuthorize("hasRole('ADMIN')")
class StaffController {

    record CreateStaffRequest(
            @NotNull(message = "{validation.required}")
            @Pattern(regexp = "[a-z0-9._-]{3,50}", message = "{validation.username}") String username,
            @NotBlank(message = "{validation.required}")
            @Size(max = 100, message = "{validation.too-long}") String firstName,
            @NotBlank(message = "{validation.required}")
            @Size(max = 100, message = "{validation.too-long}") String lastName,
            @NotEmpty(message = "{validation.roles}") Set<@NotNull Role> roles,
            @NotNull(message = "{validation.required}") String password) {
    }

    record UpdateStaffRequest(
            @NotBlank(message = "{validation.required}")
            @Size(max = 100, message = "{validation.too-long}") String firstName,
            @NotBlank(message = "{validation.required}")
            @Size(max = 100, message = "{validation.too-long}") String lastName,
            @NotEmpty(message = "{validation.roles}") Set<@NotNull Role> roles,
            @NotNull(message = "{validation.required}") Boolean active,
            @NotNull(message = "{validation.required}") Long version) {
    }

    record ResetPasswordRequest(@NotNull(message = "{validation.required}") String password) {
    }

    private final StaffService service;

    StaffController(StaffService service) {
        this.service = service;
    }

    @GetMapping
    List<StaffResponse> list() {
        return service.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    StaffResponse create(@Valid @RequestBody CreateStaffRequest request) {
        return service.create(request.username(), request.firstName(), request.lastName(), request.roles(),
                request.password());
    }

    @PutMapping("/{id}")
    StaffResponse update(@PathVariable long id, @Valid @RequestBody UpdateStaffRequest request) {
        return service.update(id, request.firstName(), request.lastName(), request.roles(), request.active(),
                request.version());
    }

    @PostMapping("/{id}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resetPassword(@PathVariable long id, @Valid @RequestBody ResetPasswordRequest request) {
        service.resetPassword(id, request.password());
    }
}
