package rs.elan.app.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.jayway.jsonpath.JsonPath;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import rs.elan.app.clients.Language;
import rs.elan.app.integrations.ChatAssistant;
import rs.elan.app.integrations.ChatAssistant.Assessment;
import rs.elan.app.integrations.ChatAssistant.Category;
import rs.elan.app.integrations.ChatAssistant.Context;
import rs.elan.app.integrations.ChatAssistant.Tools;
import rs.elan.app.scheduling.SchedulingTest;

/** The chat from the visitor's request to the database, with a scripted assistant in place of the AI. */
class ChatTest extends SchedulingTest {

    @MockitoBean
    private ChatAssistant assistant;

    private int visitors;

    @BeforeEach
    void visitorsBook() {
        assess(Category.BOOKING, Language.sr);
        replies(tools -> "U redu.");
    }

    @Test
    void theChatbotHoldsConfirmsMovesAndCancels() {
        String chat = start();

        assertThat(asks(chat, tools -> tools.findFreeSlots(consultation, MONDAY, MONDAY)))
                .contains("Test doktor (staffId " + doctor + "): 09:00, 09:15");
        assertThat(asks(chat, tools -> hold(tools, "0605550201", "10:00"))).startsWith("Held for 10 minutes");
        long id = jdbc.sql("SELECT id FROM appointment").query(Long.class).single();
        assertThat(statusOf(id)).isEqualTo("HELD");
        assertThat(asks(chat, tools -> tools.confirmAppointment(id))).startsWith("Booked:");
        assertThat(statusOf(id)).isEqualTo("CONFIRMED");
        assertThat(asks(chat, tools -> tools.moveAppointment(id, doctor, monday("11:00")))).startsWith("Moved:");
        assertThat(jdbc.sql("SELECT starts_at FROM appointment").query(Timestamp.class).single().toInstant())
                .isEqualTo(at("11:00"));
        assertThat(asks(chat, tools -> tools.cancelAppointment(id))).isEqualTo("Cancelled.");
        assertThat(statusOf(id)).isEqualTo("CANCELLED");

        assertThat(jdbc.sql("SELECT source FROM appointment WHERE created_by IS NULL").query(String.class).single())
                .isEqualTo("WEB");
        assertThat(jdbc.sql("SELECT phone FROM client WHERE last_name = 'Posetilac'").query(String.class).single())
                .isEqualTo("+381605550201");
        assertThat(jdbc.sql("SELECT count(*) FROM audit_log WHERE entity_type = 'APPOINTMENT' AND actor_id IS NULL")
                .query(Long.class).single()).isEqualTo(4);
    }

    /** The reception hears about it even when it has already noticed the booking itself. */
    @Test
    void whatTheVisitorMovesOrCancelsIsNewForTheReceptionAgain() {
        String chat = start();
        asks(chat, tools -> hold(tools, "0605550210", "10:00"));
        long id = jdbc.sql("SELECT id FROM appointment").query(Long.class).single();
        asks(chat, tools -> tools.confirmAppointment(id));
        assertThat(unseen()).containsExactly("BOOKED");
        action(id, "seen");
        assertThat(unseen()).isEmpty();

        asks(chat, tools -> tools.moveAppointment(id, doctor, monday("11:00")));
        assertThat(unseen()).containsExactly("MOVED");
        action(id, "seen");

        asks(chat, tools -> tools.cancelAppointment(id));
        assertThat(unseen()).containsExactly("CANCELLED");
        action(id, "seen");
        assertThat(unseen()).isEmpty();
        assertThat(body(get("/api/appointments/to-inform", reception))).isEqualTo("[]");
    }

    private List<String> unseen() {
        return JsonPath.read(body(get("/api/appointments/unseen", reception)), "$[*].clientAction");
    }

    @Test
    void theHomePageLearnsWhichMessageBookedSomething() {
        String chat = start();
        replies(tools -> hold(tools, "0605550211", "10:00"));
        assertThat(say(chat, "Može u 10")).bodyJson().isEqualTo("{\"booked\": false}", JsonCompareMode.STRICT);
        long id = jdbc.sql("SELECT id FROM appointment").query(Long.class).single();
        replies(tools -> {
            tools.confirmAppointment(id);
            throw new IllegalStateException("The answer is lost, but not the appointment");
        });
        assertThat(say(chat, "Da")).bodyJson().isEqualTo("{\"booked\": true}", JsonCompareMode.STRICT);
        assertThat(statusOf(id)).isEqualTo("CONFIRMED");
    }

    @Test
    void remindersFollowTheVisitorsOwnAnswer() {
        String chat = start();
        assertThat(asks(chat, tools -> tools.setReminders(true))).startsWith("Not done");
        asks(chat, tools -> hold(tools, "0605550209", "10:00"));
        assertThat(remindersAllowed()).isFalse();

        assertThat(asks(chat, tools -> tools.setReminders(true))).startsWith("Saved");
        assertThat(remindersAllowed()).isTrue();
        asks(chat, tools -> tools.setReminders(false));
        assertThat(remindersAllowed()).isFalse();
        assertThat(jdbc.sql("SELECT count(*) FROM audit_log WHERE entity_type = 'CLIENT' AND action = 'UPDATED'")
                .query(Long.class).single()).isEqualTo(2);
    }

    private boolean remindersAllowed() {
        return jdbc.sql("SELECT reminder_consent_at IS NOT NULL FROM client WHERE last_name = 'Posetilac'")
                .query(Boolean.class).single();
    }

    @Test
    void severalVisitorsAtOnceNeverGetTheSameSlot() throws Exception {
        List<String> chats = IntStream.range(0, 6).mapToObj(i -> start()).toList();
        CountDownLatch allReady = new CountDownLatch(chats.size());
        given(assistant.reply(any(), any(), any())).willAnswer(call -> {
            Tools tools = call.getArgument(2);
            allReady.countDown();
            allReady.await(10, TimeUnit.SECONDS);
            return hold(tools, "06055503" + String.format("%02d", nextVisitor()), "10:00");
        });

        List<Callable<MvcTestResult>> messages = chats.stream()
                .map(chat -> (Callable<MvcTestResult>) () -> say(chat, "Može u 10")).toList();
        try (var executor = Executors.newFixedThreadPool(chats.size())) {
            executor.invokeAll(messages);
        }

        assertThat(chats.stream().map(this::lastText).filter(text -> text.startsWith("Held"))).hasSize(1);
        assertThat(chats.stream().map(this::lastText).filter(text -> text.contains("this slot is not free")))
                .hasSize(5);
        assertThat(jdbc.sql("SELECT count(*) FROM appointment").query(Long.class).single()).isEqualTo(1);
        // Whoever got nothing has not become a client either.
        assertThat(jdbc.sql("SELECT count(*) FROM client WHERE last_name = 'Posetilac'").query(Long.class).single())
                .isEqualTo(1);
    }

    @Test
    void theChatbotMeetsTheSameRulesAsTheReception() {
        jdbc.sql("UPDATE treatment SET requires_prior_consultation = true WHERE id = ?").param(laser).update();
        String chat = start();

        assertThat(asks(chat, tools -> tools.holdSlot("Test", "Posetilac", "0605550202", laser, doctor,
                monday("10:00")))).contains("requires a completed consultation");
        long id = confirmedInChat(chat, "0605550202", "09:00");
        jdbc.sql("UPDATE treatment SET requires_prior_consultation = false WHERE id = ?").param(laser).update();
        assertThat(asks(chat, tools -> tools.holdSlot("Test", "Posetilac", "0605550202", laser, doctor,
                monday("10:00")))).contains("needs a doctor's approval");
        assertThat(asks(chat, tools -> hold(tools, "0605550202", "07:00"))).contains("this slot is not free");
        assertThat(statusOf(id)).isEqualTo("CONFIRMED");
    }

    @Test
    void holdingAnotherSlotLetsGoOfTheFirst() {
        String chat = start();
        asks(chat, tools -> hold(tools, "0605550203", "09:00"));
        asks(chat, tools -> hold(tools, "0605550203", "10:00"));

        assertThat(jdbc.sql("SELECT status FROM appointment ORDER BY id").query(String.class).list())
                .containsExactly("CANCELLED", "HELD");
    }

    @Test
    void otherPeoplesAppointmentsAndPhoneNumbersAreOutOfReach() {
        long anas = confirmed(ana, consultation, doctor, "09:00");
        jdbc.sql("UPDATE client SET phone = '+381605550101' WHERE id = ?").param(ana).update();
        String chat = start();

        assertThat(asks(chat, tools -> tools.cancelAppointment(anas))).contains("no such");
        assertThat(asks(chat, tools -> hold(tools, "060 555 0101", "10:00"))).contains("only the reception");
        confirmedInChat(chat, "0605550204", "11:00");
        assertThat(asks(chat, tools -> tools.cancelAppointment(anas))).contains("no such");
        assertThat(asks(chat, tools -> tools.moveAppointment(anas, doctor, monday("10:00")))).contains("no such");
        assertThat(statusOf(anas)).isEqualTo("CONFIRMED");
        assertThat(get("/api/public/chat/messages", "wrong-token")).hasStatus(404);
    }

    @ParameterizedTest
    @CsvSource({"Posle tretmana me jako boli usna, sr, lekar", "I am pregnant - can I come?, en, doctor",
            "У меня отек после процедуры, ru, врач", "Після процедури болить губа, uk, лікар"})
    void medicalWordsGoToTheDoctorWithoutTheAi(String text, String language, String answer) {
        String chat = start();
        assertThat(say(chat, text)).hasStatusOk();

        verify(assistant, never()).assess(any());
        verify(assistant, never()).reply(any(), any(), any());
        assertThat(lastText(chat)).contains(answer).contains("194");
        assertThat(jdbc.sql("SELECT handler || ' ' || language FROM conversation WHERE waiting_since IS NOT NULL")
                .query(String.class).single()).isEqualTo("DOCTOR " + language);

        // Whatever follows stays between the visitor and the doctor.
        say(chat, "Od juče");
        verify(assistant, never()).assess(any());
        assertThat(jdbc.sql("SELECT category FROM message WHERE body = 'Od juče'").query(String.class).single())
                .isEqualTo("MEDICAL");
    }

    @Test
    void ukrainianVisitorsAreAnsweredInUkrainianEvenWhenAWordIsAlsoRussian() {
        String chat = start("uk");
        assertThat(lastText(chat)).startsWith("Вітаємо!");

        say(chat, "Маю симптоми, що робити?");
        assertThat(lastText(chat)).contains("лікар").contains("194");
    }

    @Test
    void ordinaryWordsThatLookMedicalAreLeftToTheAi() {
        String chat = start();
        say(chat, "Bolje mi odgovara sreda, da li tada radi lekar?");

        assertThat(lastText(chat)).isEqualTo("U redu.");
    }

    @Test
    void whatTheAiFindsMedicalGetsNoAiReply() {
        assess(Category.MEDICAL, Language.sr);
        String chat = start();
        say(chat, "Da li je ovo dobro za mene?");

        verify(assistant, never()).reply(any(), any(), any());
        assertThat(handler()).isEqualTo("DOCTOR");
    }

    @Test
    void theReceptionTakesOverComplaintsFailuresAndRequests() {
        assess(Category.COMPLAINT, Language.en);
        String complaint = start();
        say(complaint, "I am not happy with the service");
        assertThat(lastText(complaint)).contains("reception");
        assertThat(handler()).isEqualTo("RECEPTION");

        given(assistant.assess(any())).willThrow(new ChatAssistant.UnavailableException("test"));
        String failed = start();
        say(failed, "Dobar dan");
        assertThat(lastText(failed)).contains("recepciji");

        assess(Category.GENERAL, Language.sr);
        given(assistant.reply(any(), any(), any())).willThrow(new IllegalStateException("test"));
        String broken = start();
        say(broken, "Dobar dan");
        assertThat(lastText(broken)).contains("recepciji");

        String asked = start();
        asks(asked, Tools::callReception);
        assertThat(handler()).isEqualTo("RECEPTION");
    }

    @Test
    void aMedicalMessageIsPassedOnEvenWhenTheReceptionIsAnswering() {
        String chat = start();
        asks(chat, Tools::callReception);
        say(chat, "Imam otok");

        assertThat(handler()).isEqualTo("DOCTOR");
        assertThat(lastText(chat)).contains("lekar");
    }

    @Test
    void staffAnswerInTheInboxAndOnlyADoctorSeesMedicalMessages() {
        MockHttpSession doctorSession = loggedIn("doktor");
        String chat = start();
        String question = "Posle tretmana me jako boli usna i ne znam šta da radim";
        say(chat, question);

        assertThat(get("/api/conversations", reception)).bodyJson().isLenientlyEqualTo("""
                [{"handler": "DOCTOR", "channel": "WEB", "clientName": null}]""");
        assertThat(body(get("/api/conversations/1/messages", reception)))
                .contains("Posle tretmana").doesNotContain("šta da radim").contains("\"shortened\":true");
        assertThat(body(get("/api/conversations/1/messages", doctorSession))).contains(question);
        assertThat(get("/api/conversations", loggedIn("sestra"))).hasStatus(403);
        String reply = "{\"text\": \"Javite se odmah telefonom, molim Vas, da se dogovorimo.\"}";
        assertThat(send(HttpMethod.POST, "/api/conversations/1/messages", reply, reception)).hasStatus(403);
        assertThat(send(HttpMethod.POST, "/api/conversations/1/release", "", reception)).hasStatus(403);
        assertThat(send(HttpMethod.POST, "/api/conversations/1/messages", reply, doctorSession)).hasStatus(204);

        assertThat(lastText(chat)).startsWith("Javite se odmah");
        assertThat(body(get("/api/conversations/1/messages", reception))).doesNotContain("da se dogovorimo");
        assertThat(jdbc.sql("SELECT waiting_since IS NULL FROM conversation").query(Boolean.class).single()).isTrue();
        assertThat(jdbc.sql("SELECT actor_id FROM audit_log WHERE entity_type = 'MESSAGE'").query(Long.class)
                .single()).isEqualTo(doctor);

        assertThat(send(HttpMethod.POST, "/api/conversations/1/release", "", doctorSession)).hasStatus(204);
        given(assistant.reply(any(), any(), any())).willAnswer(call -> {
            assertThat(call.<List<ChatAssistant.Turn>>getArgument(0)).noneMatch(turn ->
                    turn.text().contains("boli") || turn.text().contains("telefonom"));
            return "Tu sam.";
        });
        say(chat, "Hvala, sada bih zakazala");
        assertThat(lastText(chat)).isEqualTo("Tu sam.");
    }

    @Test
    void someoneSignedInIsStillAVisitorInTheChat() {
        String token = JsonPath.read(body(mvc.post().uri("/api/public/chat/conversations").session(reception)
                .contentType(MediaType.APPLICATION_JSON).content("{\"language\": \"sr\"}").exchange()), "$.token");
        replies(tools -> hold(tools, "0605550205", "10:00"));
        mvc.post().uri("/api/public/chat/messages").session(reception).header("X-Chat-Token", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"text\": \"Može\"}").exchange();

        assertThat(jdbc.sql("SELECT count(*) FROM audit_log WHERE actor_id IS NOT NULL").query(Long.class).single())
                .isZero();
    }

    @Test
    void messagesAreLimitedPerAddressAndInLength() {
        String chat = start();
        assertThat(say(chat, "a".repeat(1001))).hasStatus(400);
        assertThat(say(chat, " ")).hasStatus(400);
        RequestPostProcessor sameAddress = from("10.9.9.9");
        for (int i = 0; i < 20; i++) {
            assertThat(say(chat, "Dobar dan", sameAddress)).hasStatusOk();
        }
        assertThat(say(chat, "Dobar dan", sameAddress)).hasStatus(429);
        assertThat(say(chat, "Dobar dan")).hasStatusOk();
    }

    private long confirmedInChat(String chat, String phone, String time) {
        asks(chat, tools -> hold(tools, phone, time));
        long id = jdbc.sql("SELECT max(id) FROM appointment").query(Long.class).single();
        assertThat(asks(chat, tools -> tools.confirmAppointment(id))).startsWith("Booked:");
        return id;
    }

    private String hold(Tools tools, String phone, String time) {
        return tools.holdSlot("Test", "Posetilac", phone, consultation, doctor, monday(time));
    }

    private static LocalDateTime monday(String time) {
        return MONDAY.atTime(LocalTime.parse(time));
    }

    private void assess(Category category, Language language) {
        doReturn(new Assessment(category, language)).when(assistant).assess(any());
    }

    private void replies(Function<Tools, String> script) {
        doAnswer(call -> script.apply(call.getArgument(2)))
                .when(assistant).reply(any(), any(Context.class), any());
    }

    /** Lets the assistant do something and returns what it learned, which it passes on as its reply. */
    private String asks(String chat, Function<Tools, String> script) {
        replies(script);
        assertThat(say(chat, "Poruka")).hasStatusOk();
        return lastText(chat);
    }

    private String start() {
        return start("sr");
    }

    private String start(String language) {
        MvcTestResult result = mvc.post().uri("/api/public/chat/conversations").with(from("10.0.0." + nextVisitor()))
                .contentType(MediaType.APPLICATION_JSON).content("{\"language\": \"%s\"}".formatted(language))
                .exchange();
        assertThat(result).hasStatus(201);
        return JsonPath.read(body(result), "$.token");
    }

    private synchronized int nextVisitor() {
        return ++visitors;
    }

    private MvcTestResult say(String chat, String text) {
        return say(chat, text, from("10.1.0." + nextVisitor()));
    }

    private MvcTestResult say(String chat, String text, RequestPostProcessor address) {
        return mvc.post().uri("/api/public/chat/messages").with(address).header("X-Chat-Token", chat)
                .contentType(MediaType.APPLICATION_JSON).content("{\"text\": \"%s\"}".formatted(text)).exchange();
    }

    private MvcTestResult get(String path, String chat) {
        return mvc.get().uri(path).header("X-Chat-Token", chat).exchange();
    }

    private String lastText(String chat) {
        List<String> texts = JsonPath.read(body(get("/api/public/chat/messages", chat)), "$[*].text");
        return texts.getLast();
    }

    private String handler() {
        return jdbc.sql("SELECT handler FROM conversation ORDER BY id DESC LIMIT 1").query(String.class).single();
    }

    private static RequestPostProcessor from(String address) {
        return request -> {
            request.setRemoteAddr(address);
            return request;
        };
    }
}
