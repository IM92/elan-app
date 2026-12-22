package rs.elan.app.analytics;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import rs.elan.app.analytics.AnalyticsService.Analytics;

@RestController
@RequestMapping("/api/analytics")
@PreAuthorize("hasRole('ADMIN')")
class AnalyticsController {

    record VisitorsNow(int visitors) {
    }

    private final AnalyticsService service;
    private final VisitService visits;

    AnalyticsController(AnalyticsService service, VisitService visits) {
        this.service = service;
        this.visits = visits;
    }

    @GetMapping
    Analytics analytics(@RequestParam(defaultValue = "30") @Min(1) @Max(366) int days) {
        return service.lastDays(days);
    }

    @GetMapping("/now")
    VisitorsNow now() {
        return new VisitorsNow(visits.visitorsNow());
    }
}
