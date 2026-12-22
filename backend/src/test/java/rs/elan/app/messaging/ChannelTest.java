package rs.elan.app.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import rs.elan.app.integrations.InstagramClient;
import rs.elan.app.integrations.NotDeliveredException;
import rs.elan.app.integrations.SmsClient;
import rs.elan.app.integrations.WhatsAppClient;
import rs.elan.app.messaging.ChannelService.Incoming;
import rs.elan.app.messaging.Conversation.Channel;
import rs.elan.app.scheduling.SchedulingTest;

/** Instagram, WhatsApp and SMS from an arriving message to the answer that goes back. */
class ChannelTest extends SchedulingTest {

    private static final String REPLY = "{\"text\": \"Imamo u 10.\"}";

    @MockitoBean
    private InstagramClient instagram;

    @MockitoBean
    private WhatsAppClient whatsApp;

    @MockitoBean
    private SmsClient sms;

    @Autowired
    private ChannelService channels;

    private MockHttpSession doctorSession;

    @BeforeEach
    void doctorSignsIn() {
        doctorSession = loggedIn("doktor");
    }

    @Test
    void answersGoBackThroughTheChannelTheyCameFrom() {
        receive(Channel.INSTAGRAM, "ana.test", "m1", "Da li imate termin?");
        receive(Channel.WHATSAPP, "Mila", "m1", "Koja je cena?");
        receive(Channel.SMS, "+38160555990", "m1", "Koja je cena?");

        assertThat(get("/api/conversations", reception)).bodyJson().isLenientlyEqualTo("""
                [{"channel": "INSTAGRAM", "handler": "RECEPTION", "contactName": "ana.test"},
                 {"channel": "WHATSAPP", "handler": "RECEPTION", "contactName": "Mila"},
                 {"channel": "SMS", "handler": "RECEPTION", "contactName": "+38160555990"}]""");
        assertThat(post(1, "messages", REPLY, reception)).hasStatus(204);
        assertThat(post(2, "messages", REPLY, reception)).hasStatus(204);
        assertThat(post(3, "messages", REPLY, reception)).hasStatus(204);

        verify(instagram).send("id-ana.test", "Imamo u 10.");
        verify(whatsApp).send("id-Mila", "Imamo u 10.");
        verify(sms).send("id-+38160555990", "Imamo u 10.");
        assertThat(waiting()).isZero();
        assertThat(jdbc.sql("SELECT count(*) FROM audit_log WHERE entity_type = 'MESSAGE'").query(Long.class).single())
                .isEqualTo(3);
    }

    @Test
    void anAnswerThatWasNotDeliveredIsNotSaved() {
        receive(Channel.WHATSAPP, "Mila", "m1", "Koja je cena?");
        willThrow(new NotDeliveredException("test")).given(whatsApp).send(any(), any());

        MvcTestResult reply = post(1, "messages", REPLY, reception);
        assertThat(reply).hasStatus(502);
        assertThat(code(reply)).isEqualTo("not-delivered");
        assertThat(jdbc.sql("SELECT count(*) FROM message").query(Long.class).single()).isEqualTo(1);
        assertThat(waiting()).isEqualTo(1);
    }

    @Test
    void aRepeatedDeliveryIsStoredOnceAlsoWhenBothArriveTogether() throws Exception {
        List<Callable<Void>> deliveries = IntStream.range(0, 6).<Callable<Void>>mapToObj(i -> () -> {
            receive(Channel.WHATSAPP, "Mila", "m" + i % 2, "Koja je cena?");
            return null;
        }).toList();
        try (var executor = Executors.newFixedThreadPool(6)) {
            assertThat(executor.invokeAll(deliveries)).allMatch(f -> f.state() == Future.State.SUCCESS);
        }

        assertThat(jdbc.sql("SELECT count(*) FROM conversation").query(Long.class).single()).isEqualTo(1);
        assertThat(jdbc.sql("SELECT count(*) FROM message").query(Long.class).single()).isEqualTo(2);
    }

    @Test
    void medicalMessagesGoToTheDoctorAndThenBackToTheReception() {
        receive(Channel.WHATSAPP, "Mila", "m1", "Imam otok posle tretmana i ne znam šta da radim sa tim");
        receive(Channel.WHATSAPP, "Mila", "m2", "Koja je cena?");

        assertThat(categories()).containsExactly("MEDICAL", "MEDICAL");
        assertThat(body(get("/api/conversations/1/messages", reception))).doesNotContain("šta da radim");
        assertThat(post(1, "messages", REPLY, reception)).hasStatus(403);
        assertThat(post(1, "no-answer-needed", "", reception)).hasStatus(403);
        assertThat(post(1, "messages", REPLY, doctorSession)).hasStatus(204);
        assertThat(post(1, "release", "", doctorSession)).hasStatus(204);
        assertThat(handler()).isEqualTo("RECEPTION");
        receive(Channel.WHATSAPP, "Mila", "m3", "Koja je cena?");
        assertThat(categories()).endsWith("GENERAL");
    }

    @Test
    void aPhotoIsOnlyMentioned() {
        channels.receive(new Incoming(Channel.INSTAGRAM, "x", "x", "m1", "", true));

        assertThat(get("/api/conversations/1/messages", doctorSession)).bodyJson().isLenientlyEqualTo("""
                [{"photo": true, "body": "", "category": "MEDICAL"}]""");
    }

    @Test
    void staffCorrectCategoriesButOnlyADoctorTakesMedicalAway() {
        receive(Channel.WHATSAPP, "Mila", "m1", "Nešto sasvim drugo");
        assertThat(correct(1, "BOOKING", reception)).hasStatus(403);
        assertThat(correct(1, "BOOKING", doctorSession)).hasStatus(204);
        assertThat(handler()).isEqualTo("RECEPTION");
        assertThat(waiting()).isEqualTo(1);

        assertThat(correct(1, "MEDICAL", reception)).hasStatus(204);
        assertThat(handler()).isEqualTo("DOCTOR");
        assertThat(correct(1, "SPAM", doctorSession)).hasStatus(204);
        assertThat(waiting()).isZero();
        assertThat(jdbc.sql("SELECT changes -> 'category' ->> 'to' FROM audit_log WHERE entity_type = 'MESSAGE' ORDER BY id")
                .query(String.class).list()).containsExactly("BOOKING", "MEDICAL", "SPAM");
    }

    @Test
    void aKnownInstagramAccountIsConnectedAndOthersByTheReception() {
        jdbc.sql("UPDATE client SET instagram = 'ana.test' WHERE id = ?").param(ana).update();
        receive(Channel.INSTAGRAM, "Ana.Test", "m1", "Da li imate termin?");
        receive(Channel.WHATSAPP, "Mila", "m1", "Da li imate termin?");

        assertThat(get("/api/conversations", reception)).bodyJson().extractingPath("[*].clientName").asArray()
                .containsExactly("Ana Test", null);
        String client = "{\"clientId\": %d}".formatted(mila);
        assertThat(send(HttpMethod.PUT, "/api/conversations/2/client", client, doctorSession)).hasStatus(403);
        assertThat(send(HttpMethod.PUT, "/api/conversations/2/client", client, reception)).hasStatus(204);
        assertThat(get("/api/conversations", reception)).bodyJson().extractingPath("[1].clientName")
                .isEqualTo("Mila Test");
    }

    @Test
    void aKnownPhoneNumberIsConnectedUnlessClientsShareIt() {
        jdbc.sql("UPDATE client SET phone = '+38160555991' WHERE id = ?").param(ana).update();
        channels.receive(new Incoming(Channel.SMS, "+38160555991", "+38160555991", "m1", "Koja je cena?", false));
        jdbc.sql("UPDATE client SET phone = '+38160555991' WHERE id = ?").param(mila).update();
        channels.receive(new Incoming(Channel.WHATSAPP, "+38160555991", "A", "m1", "Koja je cena?", false));

        assertThat(get("/api/conversations", reception)).bodyJson().extractingPath("[*].clientName").asArray()
                .containsExactly("Ana Test", null);
    }

    @Test
    void appsTakeNoLateAnswersButSmsDoes() {
        receive(Channel.INSTAGRAM, "ana.test", "m1", "Da li imate termin?");
        receive(Channel.WHATSAPP, "Mila", "m1", "Da li imate termin?");
        receive(Channel.SMS, "Mila", "m1", "Da li imate termin?");

        jdbc.sql("UPDATE message SET sent_at = sent_at - interval '24 hours 1 minute'").update();
        assertThat(code(post(2, "messages", REPLY, reception))).isEqualTo("reply-window");
        verify(whatsApp, never()).send(any(), any());
        jdbc.sql("UPDATE message SET sent_at = sent_at - interval '6 days'").update();
        assertThat(code(post(1, "messages", REPLY, reception))).isEqualTo("reply-window");
        verify(instagram, never()).send(any(), any());
        assertThat(post(3, "messages", REPLY, reception)).hasStatus(204);
    }

    @Test
    void theSimulationWritesAsAClient() {
        assertThat(simulate("WHATSAPP", "060 555 992", reception)).hasStatus(204);
        assertThat(simulate("INSTAGRAM", "ana.test", reception)).hasStatus(204);
        assertThat(simulate("SMS", "Mila", reception)).hasStatus(400);
        assertThat(simulate("WEB", "Mila", reception)).hasStatus(400);
        assertThat(simulate("SMS", "060 555 992", loggedIn("sestra"))).hasStatus(403);

        assertThat(get("/api/conversations", reception)).bodyJson().extractingPath("[*].contactName").asArray()
                .containsExactly("+38160555992", "ana.test");
        assertThat(get("/api/conversations/settings", reception)).bodyJson().extractingPath("simulated")
                .isEqualTo(true);
    }

    private MvcTestResult simulate(String channel, String sender, MockHttpSession session) {
        return send(HttpMethod.POST, "/api/channel-simulation", """
                {"channel": "%s", "sender": "%s", "text": "Koja je cena?", "photo": false}"""
                .formatted(channel, sender), session);
    }

    private void receive(Channel channel, String name, String messageId, String text) {
        channels.receive(new Incoming(channel, "id-" + name, name, messageId, text, false));
    }

    private MvcTestResult post(long conversation, String action, String json, MockHttpSession session) {
        return send(HttpMethod.POST, "/api/conversations/" + conversation + "/" + action, json, session);
    }

    private MvcTestResult correct(long message, String category, MockHttpSession session) {
        return send(HttpMethod.PUT, "/api/conversations/1/messages/" + message + "/category",
                "{\"category\": \"%s\"}".formatted(category), session);
    }

    private List<String> categories() {
        return jdbc.sql("SELECT category FROM message WHERE direction = 'IN' ORDER BY id").query(String.class).list();
    }

    private String handler() {
        return jdbc.sql("SELECT handler FROM conversation").query(String.class).single();
    }

    private long waiting() {
        return jdbc.sql("SELECT count(*) FROM conversation WHERE waiting_since IS NOT NULL").query(Long.class).single();
    }
}
