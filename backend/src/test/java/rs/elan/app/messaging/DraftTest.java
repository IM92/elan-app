package rs.elan.app.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import rs.elan.app.clients.Language;
import rs.elan.app.integrations.ChatAssistant;
import rs.elan.app.integrations.ChatAssistant.Assessment;
import rs.elan.app.integrations.ChatAssistant.Category;
import rs.elan.app.integrations.ChatAssistant.Context;
import rs.elan.app.integrations.ChatAssistant.Turn;
import rs.elan.app.integrations.ChatAssistant.UnavailableException;
import rs.elan.app.integrations.ReplyDraftService;
import rs.elan.app.integrations.WhatsAppClient;
import rs.elan.app.messaging.ChannelService.Incoming;
import rs.elan.app.messaging.Conversation.Channel;
import rs.elan.app.scheduling.SchedulingTest;

/** From a client's message to a suggested answer that a person approves and sends. */
class DraftTest extends SchedulingTest {

    private static final String DRAFT = "Slobodno je u 10:00.";

    @MockitoBean
    private ChatAssistant assistant;

    @MockitoBean
    private ReplyDraftService drafts;

    @MockitoBean
    private WhatsAppClient whatsApp;

    @Autowired
    private ChannelService channels;

    @BeforeEach
    void theAiAnswers() {
        given(assistant.assess(any())).willReturn(new Assessment(Category.BOOKING, Language.en));
        given(drafts.draft(any(), any(), any())).willReturn(DRAFT);
    }

    @Test
    void aSuggestionIsNotSentUntilSomebodyApprovesIt() {
        receive("m1", "Da li imate termin?");

        assertThat(draft(reception)).bodyJson().isLenientlyEqualTo("""
                {"messageId": 1, "text": "Slobodno je u 10:00."}""");
        verifyNoInteractions(whatsApp);
        assertThat(count("message")).isEqualTo(1);
        assertThat(count("conversation WHERE waiting_since IS NOT NULL")).isEqualTo(1);

        assertThat(reply(DRAFT, "1", reception)).hasStatus(204);
        verify(whatsApp).send("+38160555990", DRAFT);
        assertThat(jdbc.sql("""
                SELECT m.ai_draft FROM message m JOIN staff s ON s.id = m.approved_by
                WHERE m.direction = 'OUT' AND s.username = 'recepcija' AND m.sent_at IS NOT NULL""")
                .query(String.class).single()).isEqualTo(DRAFT);
        assertThat(audited()).containsExactly("UNCHANGED");
        assertThat(get("/api/conversations/1/messages", reception)).bodyJson().extractingPath("[*].aiDrafted")
                .asArray().containsExactly(false, true);
        // Sent once; the same suggestion is not there a second time.
        assertThat(code(reply(DRAFT, "1", reception))).isEqualTo("draft-outdated");
    }

    @Test
    void aChangedSuggestionIsRecordedAsChangedAndGapsMustBeFilled() {
        receive("m1", "Koja je cena?");
        given(drafts.draft(any(), any(), any())).willReturn("Cena je [cena].");
        draft(reception);

        assertThat(reply("Cena je [cena].", "1", reception)).hasStatus(400);
        assertThat(reply("Cena je 50 evra.", "1", reception)).hasStatus(204);
        assertThat(audited()).containsExactly("EDITED");
    }

    @Test
    void theAiSeesNothingMedicalAndNoNames() {
        jdbc.sql("UPDATE client SET phone = '+38160555990' WHERE id = ?").param(ana).update();
        receive("m1", "Imam otok na licu");
        send(HttpMethod.POST, "/api/conversations/1/release", "", loggedIn("doktor"));
        receive("m2", "Da li imate termin?");

        assertThat(draft(reception)).hasStatusOk();

        ArgumentCaptor<List<Turn>> conversation = ArgumentCaptor.captor();
        ArgumentCaptor<Context> context = ArgumentCaptor.captor();
        verify(drafts).draft(conversation.capture(), context.capture(), any());
        assertThat(conversation.getValue()).containsExactly(new Turn(true, "Da li imate termin?"));
        assertThat(context.getValue().language()).isEqualTo(Language.en);
        assertThat(context.getValue().situation()).contains("no upcoming appointments").doesNotContain("Ana");
    }

    @Test
    void medicalMessagesGetNoSuggestionFromAnybody() {
        receive("m1", "Imam otok na licu");

        assertThat(code(draft(reception))).isEqualTo("no-draft");
        assertThat(code(draft(loggedIn("doktor")))).isEqualTo("no-draft");
        verifyNoInteractions(assistant, drafts);
    }

    @Test
    void whatTheAiRecognisesAsMedicalGoesToTheDoctorWithoutASuggestion() {
        receive("m1", "Da li imate termin?");
        given(assistant.assess(any())).willReturn(new Assessment(Category.MEDICAL, Language.sr));

        assertThat(code(draft(reception))).isEqualTo("draft-medical");
        verify(drafts, never()).draft(any(), any(), any());
        assertThat(count("conversation WHERE handler = 'DOCTOR' AND waiting_since IS NOT NULL")).isEqualTo(1);
        assertThat(count("message WHERE category = 'MEDICAL'")).isEqualTo(1);
    }

    @Test
    void aSuggestionIsDroppedWhenTheConversationTurnsMedical() {
        receive("m1", "Da li imate termin?");
        draft(reception);
        receive("m2", "I lice mi je otečeno");

        assertThat(reply(DRAFT, "1", reception)).hasStatus(403);
        assertThat(code(reply(DRAFT, "1", loggedIn("doktor")))).isEqualTo("no-draft");
        verifyNoInteractions(whatsApp);
    }

    @Test
    void aMessageThatArrivesMeanwhileMakesTheSuggestionOutdated() {
        receive("m1", "Da li imate termin?");
        given(drafts.draft(any(), any(), any())).willAnswer(call -> {
            receive("m2", "Zapravo, koja je cena?");
            return DRAFT;
        });

        assertThat(code(draft(reception))).isEqualTo("draft-outdated");
        assertThat(count("message WHERE ai_draft IS NOT NULL")).isZero();
    }

    @Test
    void answeredAndUnsortedMessagesGetNoSuggestionAndNursesCannotAsk() {
        receive("m1", "Da li imate termin?");
        jdbc.sql("UPDATE message SET category = NULL").update();
        assertThat(code(draft(reception))).isEqualTo("no-draft");
        jdbc.sql("UPDATE message SET category = 'BOOKING'").update();
        assertThat(reply("Imamo.", "null", reception)).hasStatus(204);
        assertThat(code(draft(reception))).isEqualTo("no-draft");
        assertThat(draft(loggedIn("sestra"))).hasStatus(403);
        assertThat(audited()).containsOnlyNulls();
    }

    @Test
    void aFailureOfTheAiIsSaidPlainly() {
        receive("m1", "Da li imate termin?");
        given(drafts.draft(any(), any(), any())).willThrow(new UnavailableException("test"));

        MvcTestResult result = draft(reception);
        assertThat(result).hasStatus(502);
        assertThat(code(result)).isEqualTo("draft-unavailable");
    }

    private void receive(String messageId, String text) {
        channels.receive(new Incoming(Channel.WHATSAPP, "+38160555990", "Test", messageId, text, false));
    }

    private MvcTestResult draft(MockHttpSession session) {
        return send(HttpMethod.POST, "/api/conversations/1/draft", "", session);
    }

    private MvcTestResult reply(String text, String draftMessageId, MockHttpSession session) {
        return send(HttpMethod.POST, "/api/conversations/1/messages",
                "{\"text\": \"%s\", \"draftMessageId\": %s}".formatted(text, draftMessageId), session);
    }

    private List<String> audited() {
        return jdbc.sql("SELECT changes -> 'aiDraft' ->> 'to' FROM audit_log WHERE entity_type = 'MESSAGE' ORDER BY id")
                .query((row, i) -> row.getString(1)).list();
    }

    private long count(String from) {
        return jdbc.sql("SELECT count(*) FROM " + from).query(Long.class).single();
    }
}
