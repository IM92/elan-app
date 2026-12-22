package rs.elan.app.messaging;

import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rs.elan.app.clients.ClientService;
import rs.elan.app.integrations.ChatAssistant.Category;
import rs.elan.app.integrations.InstagramClient;
import rs.elan.app.integrations.SmsClient;
import rs.elan.app.integrations.WhatsAppClient;
import rs.elan.app.messaging.Conversation.Channel;
import rs.elan.app.messaging.Conversation.Handler;

/** Messages to and from Instagram, WhatsApp and SMS. Nothing here answers by itself; staff do. */
@Service
class ChannelService {

    /**
     * @param senderId the phone number in the international form, or on Instagram the id of the account
     * @param senderName the account on Instagram, the name in the profile on WhatsApp, the number for SMS
     * @param messageId the app's own id, the same when it delivers a message again
     * @param text empty when only a photo was sent
     */
    record Incoming(Channel channel, String senderId, String senderName, String messageId, String text,
            boolean photo) {
    }

    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final ClientService clients;
    private final InstagramClient instagram;
    private final WhatsAppClient whatsApp;
    private final SmsClient sms;
    private final Clock clock;

    ChannelService(ConversationRepository conversations, MessageRepository messages, ClientService clients,
            InstagramClient instagram, WhatsAppClient whatsApp, SmsClient sms, Clock clock) {
        this.conversations = conversations;
        this.messages = messages;
        this.clients = clients;
        this.instagram = instagram;
        this.whatsApp = whatsApp;
        this.sms = sms;
        this.clock = clock;
    }

    /** A message that is delivered twice is stored once. */
    @Transactional
    void receive(Incoming incoming) {
        conversations.addIfMissing(incoming.channel().name(), incoming.senderId(), clock.instant());
        Conversation conversation = conversations.lockByContact(incoming.channel(), incoming.senderId());
        if (messages.existsByConversationIdAndExternalId(conversation.getId(), incoming.messageId())) {
            return;
        }
        conversation.isWith(incoming.senderName());
        if (conversation.getClient() == null) {
            (incoming.channel() == Channel.INSTAGRAM ? clients.findByInstagram(incoming.senderName())
                    : clients.findByPhone(incoming.senderId())).ifPresent(conversation::belongsTo);
        }
        Message message = messages.save(Message.incoming(conversation.getId(), incoming.text(), incoming.photo(),
                incoming.messageId(), clock.instant()));
        // What follows a medical message belongs to it until the doctor says otherwise.
        message.assess(conversation.getHandler() == Handler.DOCTOR ? Category.MEDICAL
                : MessageSorter.sort(incoming.text(), incoming.photo()));
        conversation.messageAt(clock.instant());
        conversation.handOver(message.getCategory() == Category.MEDICAL ? Handler.DOCTOR : Handler.RECEPTION,
                clock.instant());
    }

    /** Does nothing for the website chat, where the visitor's page fetches the answer. */
    void send(Conversation conversation, String text) {
        switch (conversation.getChannel()) {
            case INSTAGRAM -> instagram.send(conversation.getContactId(), text);
            case WHATSAPP -> whatsApp.send(conversation.getContactId(), text);
            case SMS -> sms.send(conversation.getContactId(), text);
            case WEB -> { }
        }
    }
}
