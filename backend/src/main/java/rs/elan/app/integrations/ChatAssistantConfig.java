package rs.elan.app.integrations;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class ChatAssistantConfig {

    @Bean
    ChatAssistant chatAssistant(@Value("${elan.chatbot.api-key}") String apiKey,
            @Value("${elan.chatbot.base-url}") String baseUrl, @Value("${elan.chatbot.model}") String model) {
        return apiKey.isBlank() ? new FakeChatAssistant() : new ClaudeChatAssistant(apiKey, baseUrl, model);
    }
}
