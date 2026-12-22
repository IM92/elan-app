package rs.elan.app.analytics;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import rs.elan.app.common.ClinicTime;

/** Counts visits to the home page without cookies and without storing anything about the visitor. */
@Service
class VisitService {

    /** An open page reports every 30 seconds, so one lost report does not make the visitor disappear. */
    private static final Duration PRESENT_FOR = Duration.ofSeconds(75);

    private final JdbcClient jdbc;
    private final Clock clock;
    /** Open pages and when each last reported. Kept in memory only, which is enough for one server. */
    private final Map<UUID, Instant> openPages = new ConcurrentHashMap<>();

    VisitService(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    void count(VisitStep step, VisitSource source) {
        add(ClinicTime.dayOf(clock.instant()), step, source, 1);
    }

    /** One statement, so that visits at the same moment are all counted. */
    void add(LocalDate day, VisitStep step, VisitSource source, int visits) {
        jdbc.sql("""
                INSERT INTO website_visit_count (day, source, step, visits) VALUES (?, ?, ?, ?)
                ON CONFLICT (day, source, step)
                    DO UPDATE SET visits = website_visit_count.visits + excluded.visits""")
                .params(day, source.name(), step.name(), visits).update();
    }

    void pageIs(boolean open, UUID page) {
        if (open) {
            openPages.put(page, clock.instant());
        } else {
            openPages.remove(page);
        }
        forgetClosedPages();
    }

    int visitorsNow() {
        forgetClosedPages();
        return openPages.size();
    }

    private void forgetClosedPages() {
        Instant oldest = clock.instant().minus(PRESENT_FOR);
        openPages.values().removeIf(reported -> reported.isBefore(oldest));
    }
}
