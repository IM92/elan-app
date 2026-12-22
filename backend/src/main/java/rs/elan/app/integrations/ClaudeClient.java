package rs.elan.app.integrations;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicException;
import com.anthropic.models.beta.AnthropicBeta;
import com.anthropic.models.beta.messages.BetaCacheControlEphemeral;
import com.anthropic.models.beta.messages.BetaContentBlockParam;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.BetaMessageParam;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.BetaTextBlockParam;
import com.anthropic.models.beta.messages.BetaToolResultBlockParam;
import com.anthropic.models.beta.messages.BetaToolUseBlock;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.anthropic.services.blocking.beta.MessageService;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import rs.elan.app.integrations.ChatAssistant.Turn;
import rs.elan.app.integrations.ChatAssistant.UnavailableException;

/** Claude through the Messages API. Nothing from a conversation is ever logged here. */
class ClaudeClient {

    private static final long MAX_TOKENS = 8000;
    /** More rounds than any sensible booking needs; stops a conversation that goes in circles. */
    private static final int MAX_ROUNDS = 8;

    private final AnthropicClient client;
    private final String model;

    ClaudeClient(String apiKey, String baseUrl, String model) {
        this.client = AnthropicOkHttpClient.builder().apiKey(apiKey).baseUrl(baseUrl)
                .timeout(Duration.ofSeconds(45)).maxRetries(1).build();
        this.model = model;
    }

    MessageService messages() {
        return client.beta().messages();
    }

    /** Runs the tools that Claude asks for until its answer is ready. */
    String converse(MessageCreateParams.Builder params, Function<BetaToolUseBlock, String> run) {
        try {
            for (int round = 0; round < MAX_ROUNDS; round++) {
                BetaMessage response = messages().create(params.build());
                BetaStopReason stop = response.stopReason().orElse(null);
                if (!BetaStopReason.TOOL_USE.equals(stop)) {
                    requireEndOfTurn(stop);
                    return textOf(response);
                }
                params.addMessage(response);
                List<BetaContentBlockParam> results = new ArrayList<>();
                response.content().stream().flatMap(block -> block.toolUse().stream()).forEach(call ->
                        results.add(BetaContentBlockParam.ofToolResult(BetaToolResultBlockParam.builder()
                                .toolUseId(call.id()).content(run.apply(call)).build())));
                params.addMessage(BetaMessageParam.ofUserOfContentBlockParams(results));
            }
        } catch (AnthropicException e) {
            throw unavailable(e);
        }
        throw new UnavailableException("too many rounds");
    }

    MessageCreateParams.Builder request(String system, List<Turn> conversation) {
        MessageCreateParams.Builder params = MessageCreateParams.builder()
                .model(model)
                .maxTokens(MAX_TOKENS)
                // Another model answers when the first one's safety filter wrongly stops a harmless request.
                .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                .fallbacksDefault()
                .systemOfBetaTextBlockParams(List.of(BetaTextBlockParam.builder().text(system)
                        .cacheControl(BetaCacheControlEphemeral.builder().build()).build()));
        for (Turn turn : conversation) {
            params.addMessage(turn.fromVisitor() ? BetaMessageParam.ofUser(turn.text())
                    : BetaMessageParam.ofAssistant(turn.text()));
        }
        return params;
    }

    private static String textOf(BetaMessage response) {
        String text = response.content().stream().flatMap(block -> block.text().stream())
                .map(block -> block.text()).collect(Collectors.joining("\n")).strip();
        if (text.isEmpty()) {
            throw new UnavailableException("no text");
        }
        return text;
    }

    static void requireEndOfTurn(BetaStopReason stop) {
        if (!BetaStopReason.END_TURN.equals(stop)) {
            throw new UnavailableException("stopped: " + stop);
        }
    }

    /** Only the kind of error is kept, because its message can quote the conversation. */
    static UnavailableException unavailable(AnthropicException e) {
        return new UnavailableException(e.getClass().getSimpleName());
    }
}
