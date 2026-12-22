package rs.elan.app.integrations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import com.jayway.jsonpath.JsonPath;
import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import rs.elan.app.clients.Language;
import rs.elan.app.integrations.ChatAssistant.Assessment;
import rs.elan.app.integrations.ChatAssistant.Category;
import rs.elan.app.integrations.ChatAssistant.Context;
import rs.elan.app.integrations.ChatAssistant.Tools;
import rs.elan.app.integrations.ChatAssistant.Turn;
import rs.elan.app.integrations.ChatAssistant.UnavailableException;

/** The conversation with the Claude API, against a local server that plays back prepared answers. */
class ClaudeChatAssistantTest {

    private static final List<Turn> HELLO = List.of(new Turn(true, "Zdravo"));
    private static final Context CONTEXT = new Context(Language.sr, "- id 1: Konsultacija", "It is now Monday.");

    private final Deque<String> answers = new ArrayDeque<>();
    private final List<String> requests = new ArrayList<>();
    private final Tools tools = mock();
    private HttpServer server;
    private ClaudeChatAssistant assistant;
    private ClaudeReplyDraftService drafts;

    @BeforeEach
    void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            requests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            String answer = answers.poll();
            byte[] body = (answer == null ? "{}" : answer).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(answer == null ? 400 : 200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        var claude = new ClaudeClient("test-key", "http://127.0.0.1:" + server.getAddress().getPort(),
                "claude-opus-5-6");
        assistant = new ClaudeChatAssistant(claude);
        drafts = new ClaudeReplyDraftService(claude);
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void runsToolsUntilTheAnswerIsReady() {
        given(tools.findFreeSlots(1, LocalDate.of(2027, 1, 4), LocalDate.of(2027, 1, 5))).willReturn("09:00");
        given(tools.holdSlot("Test", "Osoba", "060 555 0101", 1, 2, LocalDateTime.of(2027, 1, 4, 9, 0)))
                .willReturn("Held");
        answer("tool_use", """
                {"type": "tool_use", "id": "a", "name": "find_free_slots",
                 "input": {"treatmentId": 1, "from": "2027-01-04", "to": "2027-01-05"}}""");
        answer("tool_use", """
                {"type": "tool_use", "id": "b", "name": "hold_slot", "input": {"firstName": "Test",
                 "lastName": "Osoba", "phone": "060 555 0101", "treatmentId": 1, "staffId": 2,
                 "startsAt": "2027-01-04T09:00"}},
                {"type": "tool_use", "id": "c", "name": "find_free_slots",
                 "input": {"treatmentId": 1, "from": "sutra", "to": "2027-01-05"}}""");
        answer("end_turn", text("Da li potvrđujete?"));

        assertThat(assistant.reply(HELLO, CONTEXT, tools)).isEqualTo("Da li potvrđujete?");

        assertThat(JsonPath.<List<String>>read(requests.getFirst(), "$.tools[*].name")).containsExactlyInAnyOrder(
                "find_free_slots", "hold_slot", "confirm_appointment", "move_appointment", "cancel_appointment",
                "set_reminders", "call_reception");
        assertThat(JsonPath.<String>read(requests.getFirst(), "$.system[0].text")).contains("- id 1: Konsultacija");
        assertThat(JsonPath.<List<String>>read(requests.getFirst(), "$.messages[*].role"))
                .containsExactly("user", "system");
        List<String> results = JsonPath.read(requests.getLast(), "$.messages[-1:].content[*].content");
        assertThat(results).hasSize(2).first().isEqualTo("Held");
        assertThat(results.getLast()).startsWith("Not done");
    }

    @Test
    void aMissingAnswerAboutRemindersIsNotAYes() {
        given(tools.setReminders(true)).willReturn("Saved");
        answer("tool_use", """
                {"type": "tool_use", "id": "a", "name": "set_reminders", "input": {"wanted": true}},
                {"type": "tool_use", "id": "b", "name": "set_reminders", "input": {}}""");
        answer("end_turn", text("Podsetnik je uključen."));

        assistant.reply(HELLO, CONTEXT, tools);

        assertThat(JsonPath.<List<String>>read(requests.getLast(), "$.messages[-1:].content[*].content"))
                .satisfiesExactly(yes -> assertThat(yes).isEqualTo("Saved"),
                        missing -> assertThat(missing).startsWith("Not done"));
        verify(tools).setReminders(true);
        verifyNoMoreInteractions(tools);
    }

    @Test
    void aSuggestionCanOnlyLookUpFreeSlots() {
        answer("tool_use", """
                {"type": "tool_use", "id": "a", "name": "find_free_slots",
                 "input": {"treatmentId": 1, "from": "2027-01-04", "to": "2027-01-05"}}""");
        answer("end_turn", text("Slobodno je u 9:00."));

        assertThat(drafts.draft(HELLO, CONTEXT, (treatment, from, to) -> treatment + " " + from + " " + to))
                .isEqualTo("Slobodno je u 9:00.");

        assertThat(JsonPath.<List<String>>read(requests.getFirst(), "$.tools[*].name"))
                .containsExactly("find_free_slots");
        assertThat(JsonPath.<List<String>>read(requests.getLast(), "$.messages[-1:].content[*].content"))
                .containsExactly("1 2027-01-04 2027-01-05");
    }

    @Test
    void readsTheAssessment() {
        answer("end_turn", text("{\\\"category\\\": \\\"MEDICAL\\\", \\\"language\\\": \\\"ru\\\"}"));

        assertThat(assistant.assess(HELLO)).isEqualTo(new Assessment(Category.MEDICAL, Language.ru));
        assertThat(JsonPath.<String>read(requests.getFirst(), "$.output_config.format.type")).isEqualTo("json_schema");
    }

    @Test
    void aRefusedMessageCountsAsMedical() {
        answer("refusal", "");
        assertThat(assistant.assess(HELLO).category()).isEqualTo(Category.MEDICAL);
    }

    @Test
    void anythingUnfinishedIsUnavailableAndRunsNoTools() {
        answer("max_tokens", """
                {"type": "tool_use", "id": "a", "name": "call_reception", "input": {"reason": "x"}}""");
        assertThatThrownBy(() -> assistant.reply(HELLO, CONTEXT, tools)).isInstanceOf(UnavailableException.class);
        assertThatThrownBy(() -> assistant.reply(HELLO, CONTEXT, tools)).isInstanceOf(UnavailableException.class)
                .hasMessage("BadRequestException");
        verifyNoInteractions(tools);
    }

    private static String text(String text) {
        return "{\"type\": \"text\", \"text\": \"" + text + "\"}";
    }

    private void answer(String stopReason, String content) {
        answers.add("""
                {"id": "msg", "type": "message", "role": "assistant", "model": "claude-opus-5-6",
                 "stop_reason": "%s", "stop_sequence": null, "content": [%s],
                 "usage": {"input_tokens": 1, "output_tokens": 1}}""".formatted(stopReason, content));
    }
}
