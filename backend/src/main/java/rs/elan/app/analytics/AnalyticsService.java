package rs.elan.app.analytics;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rs.elan.app.common.ClinicTime;
import rs.elan.app.scheduling.AppointmentSource;

/**
 * Totals for the owner, read straight from the tables of the other features. It only counts: no names,
 * phone numbers or message texts are read.
 */
@Service
@Transactional(readOnly = true)
class AnalyticsService {

    /** Days, sources and steps without visits are left out. */
    record VisitCount(LocalDate day, VisitSource source, VisitStep step, int visits) {
    }

    record Bookings(AppointmentSource source, int count) {
    }

    /**
     * @param conversations website chats in which the visitor wrote something
     * @param chatBookings appointments confirmed in the website chat; also among the bookings from the website
     * @param repliesUnchanged suggested replies that staff sent as they were
     * @param repliesEdited suggested replies that staff changed before sending
     */
    record AiUse(int conversations, int visitorMessages, int chatBookings, int repliesUnchanged, int repliesEdited) {
    }

    record Analytics(LocalDate from, LocalDate to, List<VisitCount> visits, List<Bookings> bookings, AiUse ai) {
    }

    private final JdbcClient jdbc;
    private final Clock clock;

    AnalyticsService(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** The given number of days up to and including today. */
    Analytics lastDays(int days) {
        LocalDate to = ClinicTime.dayOf(clock.instant());
        LocalDate from = to.minusDays(days - 1L);
        List<VisitCount> visits = jdbc.sql("""
                        SELECT day, source, step, visits FROM website_visit_count
                        WHERE day BETWEEN :from AND :to ORDER BY day, source, step""")
                .param("from", from).param("to", to).query(VisitCount.class).list();
        return new Analytics(from, to, visits, bookings(from, to), aiUse(from, to));
    }

    /**
     * Appointments by the moment they were confirmed, which only the audit log knows. One that was cancelled
     * later still counts, because it was booked.
     */
    private List<Bookings> bookings(LocalDate from, LocalDate to) {
        return inPeriod("""
                SELECT a.source, count(*) AS count
                FROM audit_log l JOIN appointment a ON a.id = l.entity_id
                WHERE l.entity_type = 'APPOINTMENT' AND l.changes -> 'status' ->> 'to' = 'CONFIRMED'
                    AND l.occurred_at >= :start AND l.occurred_at < :end
                GROUP BY a.source ORDER BY count(*) DESC, a.source""", from, to)
                .query(Bookings.class).list();
    }

    private AiUse aiUse(LocalDate from, LocalDate to) {
        return inPeriod("""
                SELECT chat.conversations, chat.visitor_messages, booked.chat_bookings,
                    replies.replies_unchanged, replies.replies_edited
                FROM (SELECT count(DISTINCT c.id) AS conversations, count(*) AS visitor_messages
                      FROM message m JOIN conversation c ON c.id = m.conversation_id
                      WHERE c.channel = 'WEB' AND m.direction = 'IN'
                          AND m.sent_at >= :start AND m.sent_at < :end) AS chat,
                     (SELECT count(*) AS chat_bookings
                      FROM audit_log l JOIN appointment a ON a.id = l.entity_id
                      WHERE l.entity_type = 'APPOINTMENT' AND l.changes -> 'status' ->> 'to' = 'CONFIRMED'
                          AND l.actor_id IS NULL AND a.source = 'WEB'
                          AND l.occurred_at >= :start AND l.occurred_at < :end
                          -- The home page books only for new clients, so whoever had a chat before booked in it.
                          AND EXISTS (SELECT 1 FROM conversation c WHERE c.channel = 'WEB'
                              AND c.client_id = a.client_id AND c.created_at < l.occurred_at)) AS booked,
                     (SELECT count(*) FILTER (WHERE l.changes -> 'aiDraft' ->> 'to' = 'UNCHANGED') AS replies_unchanged,
                          count(*) FILTER (WHERE l.changes -> 'aiDraft' ->> 'to' = 'EDITED') AS replies_edited
                      FROM audit_log l
                      WHERE l.entity_type = 'MESSAGE'
                          AND l.occurred_at >= :start AND l.occurred_at < :end) AS replies""", from, to)
                .query(AiUse.class).single();
    }

    private JdbcClient.StatementSpec inPeriod(String sql, LocalDate from, LocalDate to) {
        return jdbc.sql(sql)
                .param("start", Timestamp.from(ClinicTime.startOf(from)))
                .param("end", Timestamp.from(ClinicTime.startOf(to.plusDays(1))));
    }
}
