package rs.elan.app.common;

import java.util.List;
import java.util.Map;
import org.postgresql.util.PSQLException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Turns every failure into an RFC 7807 problem with a message in Serbian, or in the language of the visitor. */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /** Database constraints that a user can run into, and the message for each. */
    private static final Map<String, String> CONSTRAINT_MESSAGES = Map.of(
            "staff_username_key", "error.username-taken",
            "treatment_name_key", "error.name-taken",
            "room_name_key", "error.name-taken",
            "device_name_key", "error.name-taken",
            "stock_item_name_key", "error.name-taken",
            "appointment_room_excl", "error.slot-taken",
            "appointment_device_excl", "error.slot-taken",
            "appointment_staff_excl", "error.slot-taken");

    record FieldProblem(String field, String message) {
    }

    private final MessageSource messages;

    ApiExceptionHandler(MessageSource messages) {
        this.messages = messages;
    }

    @ExceptionHandler
    ProblemDetail handle(ApiException e) {
        if (e.field() == null) {
            return problem(e.status(), e.messageKey());
        }
        ProblemDetail problem = problem(e.status(), "error.validation");
        problem.setProperty("errors", List.of(new FieldProblem(e.field(), text(e.messageKey()))));
        return problem;
    }

    @ExceptionHandler
    ProblemDetail handle(AuthenticationException e) {
        return problem(HttpStatus.UNAUTHORIZED, "error.unauthenticated");
    }

    @ExceptionHandler
    ProblemDetail handle(AccessDeniedException e) {
        return problem(HttpStatus.FORBIDDEN, "error.forbidden");
    }

    @ExceptionHandler
    ProblemDetail handle(OptimisticLockingFailureException e) {
        return problem(HttpStatus.CONFLICT, "error.stale");
    }

    @ExceptionHandler
    ProblemDetail handle(DataIntegrityViolationException e) {
        if (e.getMostSpecificCause() instanceof PSQLException cause && cause.getServerErrorMessage() != null) {
            String constraint = cause.getServerErrorMessage().getConstraint();
            if (constraint != null && CONSTRAINT_MESSAGES.containsKey(constraint)) {
                return problem(HttpStatus.CONFLICT, CONSTRAINT_MESSAGES.get(constraint));
            }
        }
        return handleUnexpected(e);
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail handleUnexpected(Exception e) {
        // Exception messages can quote user data (names, phone numbers), so only the types and stack are logged.
        StringBuilder trace = new StringBuilder();
        for (Throwable t = e; t != null; t = t.getCause()) {
            trace.append(t == e ? "" : "\nCaused by: ").append(t.getClass().getName());
            for (StackTraceElement element : t.getStackTrace()) {
                trace.append("\n\tat ").append(element);
            }
        }
        log.error("Unexpected error: {}", trace);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "error.unexpected");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "error.validation");
        problem.setProperty("errors", e.getFieldErrors().stream()
                .map(error -> new FieldProblem(error.getField(), error.getDefaultMessage()))
                .toList());
        return ResponseEntity.badRequest().body(problem);
    }

    /** All other Spring MVC errors: unreadable JSON, wrong method, unknown path and so on. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception e, Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        String key = status.is5xxServerError() ? "error.unexpected"
                : status.value() == HttpStatus.NOT_FOUND.value() ? "error.not-found"
                : "error.unreadable";
        return ResponseEntity.status(status).headers(headers).body(problem(status, key));
    }

    private ProblemDetail problem(HttpStatusCode status, String messageKey) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, text(messageKey));
        // Lets the frontend react to one particular problem without comparing message texts.
        problem.setProperty("code", ApiException.codeOf(messageKey));
        return problem;
    }

    private String text(String key) {
        return messages.getMessage(key, null, LocaleContextHolder.getLocale());
    }
}
