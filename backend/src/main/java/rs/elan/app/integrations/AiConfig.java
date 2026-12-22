package rs.elan.app.integrations;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Without a key, stand-ins take the place of the AI. */
@Configuration
class AiConfig {

    /** Null without a key. */
    private final ClaudeClient claude;

    AiConfig(@Value("${elan.ai.api-key}") String apiKey, @Value("${elan.ai.base-url}") String baseUrl,
            @Value("${elan.ai.model}") String model) {
        claude = apiKey.isBlank() ? null : new ClaudeClient(apiKey, baseUrl, model);
    }

    @Bean
    ChatAssistant chatAssistant() {
        return claude == null ? new FakeChatAssistant() : new ClaudeChatAssistant(claude);
    }

    @Bean
    ReplyDraftService replyDraftService() {
        return claude == null ? new FakeReplyDraftService() : new ClaudeReplyDraftService(claude);
    }
}
