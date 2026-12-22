package rs.elan.app.analytics;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import rs.elan.app.common.RateLimiter;

/** The home page reports visits here. Open to anyone on the internet, so the numbers are an estimate, not proof. */
@RestController
@RequestMapping("/api/public/visits")
@ResponseStatus(HttpStatus.NO_CONTENT)
class VisitController {

    /** Search engines and link previews that say what they are. */
    private static final Pattern ROBOT = Pattern.compile("bot\\b|crawl|spider|externalhit", Pattern.CASE_INSENSITIVE);

    record VisitStepRequest(
            @NotNull(message = "{validation.required}") VisitStep step,
            @NotNull(message = "{validation.required}") VisitSource source) {
    }

    /**
     * @param page a random id that lives as long as the page and is never stored
     * @param open false once the visitor leaves or switches to something else
     */
    record OpenPageRequest(
            @NotNull(message = "{validation.required}") UUID page,
            @NotNull(message = "{validation.required}") Boolean open) {
    }

    private final VisitService service;
    private final RateLimiter limiter;

    VisitController(VisitService service, Clock clock) {
        this.service = service;
        // Generous, because many phones can share one address of a mobile network.
        this.limiter = new RateLimiter(120, Duration.ofMinutes(1), clock);
    }

    @PostMapping
    void count(@Valid @RequestBody VisitStepRequest body, HttpServletRequest request) {
        limiter.check(request.getRemoteAddr());
        if (!isRobot(request)) {
            service.count(body.step(), body.source());
        }
    }

    @PostMapping("/open")
    void open(@Valid @RequestBody OpenPageRequest body, HttpServletRequest request) {
        limiter.check(request.getRemoteAddr());
        if (!isRobot(request)) {
            service.pageIs(body.open(), body.page());
        }
    }

    private static boolean isRobot(HttpServletRequest request) {
        String browser = request.getHeader(HttpHeaders.USER_AGENT);
        return browser != null && ROBOT.matcher(browser).find();
    }
}
