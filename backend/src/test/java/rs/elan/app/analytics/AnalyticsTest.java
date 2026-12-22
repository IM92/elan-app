package rs.elan.app.analytics;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.sql.Types;
import java.time.LocalDate;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import rs.elan.app.common.ClinicTime;
import rs.elan.app.scheduling.SchedulingTest;

class AnalyticsTest extends SchedulingTest {

    private static final LocalDate TODAY = LocalDate.now(ClinicTime.ZONE);

    /** Every test visits from its own address, because the limit counts per address. */
    private static int addresses;

    private String address;
    private MockHttpSession owner;

    @BeforeEach
    void setUp() {
        address = "10.0.2." + ++addresses;
        insertStaff("vlasnik", "ADMIN");
        owner = loggedIn("vlasnik");
    }

    @Test
    void visitsAreCountedBySourceAndByWhatTheVisitorDid() {
        step("VISIT", "INSTAGRAM");
        step("VISIT", "INSTAGRAM");
        step("WAITLIST", "INSTAGRAM");
        step("VISIT", "DIRECT");
        step("CHAT", "DIRECT");

        assertThat(get("/api/analytics?days=7", owner)).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"from": "%1$s", "to": "%2$s", "visits": [
                    {"day": "%2$s", "source": "DIRECT", "step": "CHAT", "visits": 1},
                    {"day": "%2$s", "source": "DIRECT", "step": "VISIT", "visits": 1},
                    {"day": "%2$s", "source": "INSTAGRAM", "step": "VISIT", "visits": 2},
                    {"day": "%2$s", "source": "INSTAGRAM", "step": "WAITLIST", "visits": 1}]}"""
                .formatted(TODAY.minusDays(6), TODAY));
    }

    @Test
    void olderVisitsAreLeftOut() {
        jdbc.sql("INSERT INTO website_visit_count VALUES (?, 'DIRECT', 'VISIT', 4), (?, 'DIRECT', 'VISIT', 3)")
                .params(TODAY.minusDays(7), TODAY.minusDays(6)).update();

        assertThat(get("/api/analytics?days=7", owner)).bodyJson().extractingPath("visits[*].visits").asArray()
                .containsExactly(3);
        assertThat(get("/api/analytics?days=30", owner)).bodyJson().extractingPath("visits[*].visits").asArray()
                .containsExactly(4, 3);
    }

    @Test
    void simultaneousVisitsAreAllCounted() {
        IntStream.range(0, 40).parallel().forEach(i -> step("VISIT", "INSTAGRAM"));

        assertThat(get("/api/analytics", owner)).bodyJson().extractingPath("visits[0].visits").isEqualTo(40);
    }

    @Test
    void robotsAndUnknownStepsAreNotCounted() {
        assertThat(report("", "{\"step\": \"VISIT\", \"source\": \"DIRECT\"}", "Mozilla/5.0 (compatible; Googlebot/2.1)"))
                .hasStatus(204);
        assertThat(report("", "{\"step\": \"PURCHASE\", \"source\": \"DIRECT\"}", "Mozilla/5.0")).hasStatus(400);
        assertThat(report("", "{\"step\": \"VISIT\"}", "Mozilla/5.0")).hasStatus(400);

        assertThat(jdbc.sql("SELECT count(*) FROM website_visit_count").query(Long.class).single()).isZero();
    }

    @Test
    void anOpenPageIsOneVisitorUntilItCloses() {
        int before = visitorsNow();
        UUID page = UUID.randomUUID();
        open(page, true);
        open(page, true);
        open(UUID.randomUUID(), true);
        assertThat(visitorsNow()).isEqualTo(before + 2);

        open(page, false);
        assertThat(visitorsNow()).isEqualTo(before + 1);
    }

    @Test
    void tooManyReportsFromOneAddressAreRefused() {
        IntStream.range(0, 120).forEach(i -> step("VISIT", "DIRECT"));

        assertThat(report("", "{\"step\": \"VISIT\", \"source\": \"DIRECT\"}", "Mozilla/5.0")).hasStatus(429);
    }

    @Test
    void appointmentsCountOnceConfirmedAlsoWhenCancelledLater() {
        long website = confirmed(ana, consultation, doctor, "09:00");
        long instagram = confirmed(mila, consultation, doctor, "10:00");
        hold(insertClient("Vera"), consultation, doctor, "11:00");
        jdbc.sql("UPDATE appointment SET source = 'WEB' WHERE id = ?").param(website).update();
        jdbc.sql("UPDATE appointment SET source = 'INSTAGRAM' WHERE id = ?").param(instagram).update();
        action(instagram, "cancel");

        assertThat(get("/api/analytics", owner)).bodyJson().extractingPath("bookings").asArray().hasSize(2);
        assertThat(get("/api/analytics", owner)).bodyJson().isLenientlyEqualTo("""
                {"bookings": [{"source": "INSTAGRAM", "count": 1}, {"source": "WEB", "count": 1}],
                 "ai": {"chatBookings": 0}}""");
    }

    @Test
    void useOfTheAiIsCountedWithoutReadingAnyTexts() {
        insertConversation("WEB", ana);
        insertConversation("WEB", null);
        insertConversation("INSTAGRAM", null);
        jdbc.sql("""
                INSERT INTO message (conversation_id, direction, body, sent_at)
                VALUES (1, 'IN', 'a', now()), (1, 'IN', 'b', now()), (1, 'OUT', 'c', now()), (2, 'OUT', 'd', now()),
                    (3, 'IN', 'e', now())""").update();
        long booked = confirmed(ana, consultation, doctor, "09:00");
        jdbc.sql("UPDATE appointment SET source = 'WEB', created_by = NULL WHERE id = ?").param(booked).update();
        jdbc.sql("UPDATE audit_log SET actor_id = NULL WHERE entity_type = 'APPOINTMENT'").update();
        jdbc.sql("""
                INSERT INTO audit_log (occurred_at, action, entity_type, entity_id, changes)
                SELECT now(), 'CREATED', 'MESSAGE', 1, CAST(changes AS jsonb)
                FROM (VALUES ('{"aiDraft": {"from": null, "to": "UNCHANGED"}}'),
                    ('{"aiDraft": {"from": null, "to": "EDITED"}}'), ('{"aiDraft": {"from": null, "to": "EDITED"}}'),
                    ('{}')) AS sent (changes)""").update();

        assertThat(get("/api/analytics", owner)).bodyJson().extractingPath("ai").convertTo(
                AnalyticsService.AiUse.class).isEqualTo(new AnalyticsService.AiUse(1, 2, 1, 1, 2));
    }

    @Test
    void onlyTheOwnerSeesTheAnalytics() {
        assertThat(get("/api/analytics", reception)).hasStatus(403);
        assertThat(get("/api/analytics/now", loggedIn("doktor"))).hasStatus(403);
        assertThat(get("/api/analytics?days=0", owner)).hasStatus(400);
    }

    private void insertConversation(String channel, Long client) {
        jdbc.sql("""
                INSERT INTO conversation (channel, token_hash, contact_id, handler, client_id, created_at, last_message_at)
                VALUES (:channel, CASE WHEN :channel = 'WEB' THEN gen_random_uuid()::text END,
                    CASE WHEN :channel <> 'WEB' THEN 'simulated-test' END, 'RECEPTION', :client, now(), now())""")
                .param("channel", channel).param("client", client, Types.BIGINT).update();
    }

    private void step(String step, String source) {
        assertThat(report("", "{\"step\": \"%s\", \"source\": \"%s\"}".formatted(step, source), "Mozilla/5.0"))
                .hasStatus(204);
    }

    private void open(UUID page, boolean open) {
        assertThat(report("/open", "{\"page\": \"%s\", \"open\": %s}".formatted(page, open), "Mozilla/5.0")).hasStatus(204);
    }

    private int visitorsNow() {
        return JsonPath.read(body(get("/api/analytics/now", owner)), "$.visitors");
    }

    private MvcTestResult report(String path, String json, String browser) {
        return mvc.post().uri("/api/public/visits" + path).contentType(MediaType.APPLICATION_JSON).content(json)
                .header("User-Agent", browser)
                .with(request -> {
                    request.setRemoteAddr(address);
                    return request;
                }).exchange();
    }
}
