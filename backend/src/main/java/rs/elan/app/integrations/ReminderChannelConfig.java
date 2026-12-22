package rs.elan.app.integrations;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import rs.elan.app.integrations.ReminderChannel.Type;

@Configuration
class ReminderChannelConfig {

    private record Channel(Type type, Sender sender) implements ReminderChannel {

        @Override
        public void send(String address, String subject, String text) {
            sender.send(address, subject, text);
        }
    }

    private interface Sender {

        void send(String address, String subject, String text);
    }

    @Bean
    ReminderChannel whatsAppReminders(WhatsAppClient whatsApp) {
        return new Channel(Type.WHATSAPP, (phone, subject, text) -> whatsApp.send(phone, text));
    }

    @Bean
    ReminderChannel smsReminders(SmsClient sms) {
        return new Channel(Type.SMS, (phone, subject, text) -> sms.send(phone, text));
    }

    @Bean
    ReminderChannel emailReminders(EmailClient email) {
        return new Channel(Type.EMAIL, email::send);
    }
}
