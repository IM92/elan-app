package rs.elan.app;

import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The whole app against a real PostgreSQL. Each test starts with an empty database. */
@SpringBootTest
@AutoConfigureMockMvc
// Holds are expired by the tests themselves, not by a job running at some random moment.
@TestPropertySource(properties = {"springdoc.api-docs.enabled=true", "elan.hold-expiry-interval=1d",
        "elan.channels.simulated=true", "elan.chatbot.enabled=true", "elan.drafts.enabled=true",
        "elan.ai.api-key=",
        "elan.reminders.enabled=true", "elan.reminders.interval=1d"})
public abstract class IntegrationTest {

    protected static final String PASSWORD = "ispravna-lozinka";

    /** One container for all test classes; it stops when the test run ends. */
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    private static final AtomicInteger ADDRESSES = new AtomicInteger();

    /** Every test signs in from its own address, because wrong passwords are counted per address. */
    private final String staffAddress = "10.9.%d.%d".formatted(ADDRESSES.incrementAndGet() / 250, ADDRESSES.get() % 250);

    @Autowired
    protected MockMvcTester mvc;

    @Autowired
    protected JdbcClient jdbc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String passwordHash;

    @BeforeEach
    void emptyDatabase() {
        jdbc.sql("""
                TRUNCATE staff, staff_role, audit_log, client, treatment, treatment_role, room, device,
                    working_hours, absence, closure, same_day_approval, appointment, conversation, message,
                    waitlist_entry, task, stock_item, stock_batch, reminder, website_visit_count
                RESTART IDENTITY""").update();
    }

    protected long insertStaff(String username, String... roles) {
        if (passwordHash == null) {
            passwordHash = passwordEncoder.encode(PASSWORD);
        }
        long id = jdbc.sql("""
                        INSERT INTO staff (username, first_name, last_name, password_hash)
                        VALUES (?, 'Test', ?, ?) RETURNING id""")
                .params(username, username, passwordHash)
                .query(Long.class).single();
        for (String role : Set.of(roles)) {
            jdbc.sql("INSERT INTO staff_role VALUES (?, ?)").params(id, role).update();
        }
        return id;
    }

    protected MvcTestResult login(String username, String password, MockHttpSession session) {
        return login(username, password, session, staffAddress);
    }

    protected MvcTestResult login(String username, String password, MockHttpSession session, String address) {
        return mvc.post().uri("/api/auth/login").session(session)
                .with(SecurityMockMvcRequestPostProcessors.csrf())
                .with(request -> {
                    request.setRemoteAddr(address);
                    return request;
                })
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\": \"%s\", \"password\": \"%s\"}".formatted(username, password))
                .exchange();
    }

    protected MockHttpSession loggedIn(String username) {
        MockHttpSession session = new MockHttpSession();
        if (login(username, PASSWORD, session).getResponse().getStatus() != 200) {
            throw new AssertionError("Login failed for " + username);
        }
        return session;
    }

    protected MvcTestResult get(String path, MockHttpSession session) {
        return mvc.get().uri(path).session(session).exchange();
    }

    /** Sends JSON with a valid CSRF token. */
    protected MvcTestResult send(HttpMethod method, String path, String json, MockHttpSession session) {
        return mvc.method(method).uri(path).session(session)
                .with(SecurityMockMvcRequestPostProcessors.csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json)
                .exchange();
    }
}
