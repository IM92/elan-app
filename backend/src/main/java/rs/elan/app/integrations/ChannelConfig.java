package rs.elan.app.integrations;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Until the real connections exist, messages only go somewhere in the simulation. Everywhere else sending
 * fails, so that nobody believes a client has got an answer that was never sent.
 */
@Configuration
class ChannelConfig {

    private final boolean simulated;

    ChannelConfig(@Value("${elan.channels.simulated}") boolean simulated) {
        this.simulated = simulated;
    }

    @Bean
    InstagramClient instagramClient() {
        return (recipientId, text) -> pretendToSend();
    }

    @Bean
    WhatsAppClient whatsAppClient() {
        return (phone, text) -> pretendToSend();
    }

    @Bean
    SmsClient smsClient() {
        return (phone, text) -> pretendToSend();
    }

    @Bean
    EmailClient emailClient() {
        return (address, subject, text) -> pretendToSend();
    }

    private void pretendToSend() {
        if (!simulated) {
            throw new NotDeliveredException("This channel is not connected");
        }
    }
}
