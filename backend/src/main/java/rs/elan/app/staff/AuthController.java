package rs.elan.app.staff;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import rs.elan.app.common.ApiException;
import rs.elan.app.common.StaffPrincipal;

@RestController
@RequestMapping("/api/auth")
class AuthController {

    record LoginRequest(
            @NotNull(message = "{validation.required}") String username,
            @NotNull(message = "{validation.required}") String password) {
    }

    record ChangePasswordRequest(
            @NotNull(message = "{validation.required}") String currentPassword,
            @NotNull(message = "{validation.required}") String newPassword) {
    }

    private final LoginService loginService;
    private final StaffService staffService;
    private final StaffRepository repository;
    private final SecurityContextRepository contextRepository;

    AuthController(LoginService loginService, StaffService staffService, StaffRepository repository,
            SecurityContextRepository contextRepository) {
        this.loginService = loginService;
        this.staffService = staffService;
        this.repository = repository;
        this.contextRepository = contextRepository;
    }

    @PostMapping("/login")
    StaffResponse login(@Valid @RequestBody LoginRequest body, HttpServletRequest request,
            HttpServletResponse response) {
        Staff staff = loginService.login(body.username(), body.password(), request.getRemoteAddr())
                .orElseThrow(() -> ApiException.unauthorized("error.bad-credentials"));
        signIn(staff, request, response);
        return StaffResponse.of(staff);
    }

    @GetMapping("/me")
    StaffResponse me(@AuthenticationPrincipal StaffPrincipal principal) {
        return repository.findById(principal.id()).map(StaffResponse::of).orElseThrow(ApiException::notFound);
    }

    /** Ends every other session of this person; the current one stays signed in. */
    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changePassword(@Valid @RequestBody ChangePasswordRequest body,
            @AuthenticationPrincipal StaffPrincipal principal, HttpServletRequest request,
            HttpServletResponse response) {
        Staff staff = staffService.changeOwnPassword(principal.id(), body.currentPassword(), body.newPassword());
        signIn(staff, request, response);
    }

    private void signIn(Staff staff, HttpServletRequest request, HttpServletResponse response) {
        // A fresh session id, so that an id planted before login is worthless.
        request.getSession();
        request.changeSessionId();
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(StaffAuthentication.of(staff));
        SecurityContextHolder.setContext(context);
        contextRepository.saveContext(context, request, response);
    }
}
