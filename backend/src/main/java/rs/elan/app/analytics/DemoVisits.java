package rs.elan.app.analytics;

import java.time.LocalDate;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import rs.elan.app.common.ClinicTime;

/** Invented visits for local development: the four weeks before today. */
@Component
@Profile("demo")
class DemoVisits implements ApplicationRunner {

    private static final int DAYS = 28;

    private final JdbcClient jdbc;
    private final VisitService service;

    DemoVisits(JdbcClient jdbc, VisitService service) {
        this.jdbc = jdbc;
        this.service = service;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (jdbc.sql("SELECT count(*) FROM website_visit_count").query(Long.class).single() > 0) {
            return;
        }
        LocalDate today = LocalDate.now(ClinicTime.ZONE);
        for (int ago = DAYS; ago > 0; ago--) {
            LocalDate day = today.minusDays(ago);
            // Every seventh day stands for a new post on Instagram.
            int instagram = 9 + ago * 5 % 8 + (ago % 7 == 0 ? 16 : 0);
            service.add(day, VisitStep.VISIT, VisitSource.INSTAGRAM, instagram);
            service.add(day, VisitStep.CHAT, VisitSource.INSTAGRAM, 1 + instagram / 8);
            service.add(day, VisitStep.WAITLIST, VisitSource.INSTAGRAM, 1 + instagram / 12);
            service.add(day, VisitStep.VISIT, VisitSource.DIRECT, 4 + ago * 3 % 5);
            service.add(day, VisitStep.VISIT, VisitSource.SEARCH, 2 + ago * 5 % 6);
            if (ago % 2 == 0) {
                service.add(day, VisitStep.VISIT, VisitSource.SOCIAL, 1 + ago % 3);
                service.add(day, VisitStep.CHAT, VisitSource.SEARCH, 1);
                service.add(day, VisitStep.WAITLIST, VisitSource.DIRECT, 1);
            }
            if (ago % 5 == 0) {
                service.add(day, VisitStep.VISIT, VisitSource.REFERRAL, 2);
            }
        }
    }
}
