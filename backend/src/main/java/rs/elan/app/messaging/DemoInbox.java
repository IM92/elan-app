package rs.elan.app.messaging;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import rs.elan.app.messaging.Conversation.Channel;

/** Invented messages for local development. Comes after the clients, one of whom is writing. */
@Component
@Profile("demo")
@Order(4)
class DemoInbox implements ApplicationRunner {

    private final ChannelService service;

    DemoInbox(ChannelService service) {
        this.service = service;
    }

    /** The message ids are fixed, so starting the app again adds nothing. */
    @Override
    public void run(ApplicationArguments args) {
        receive(Channel.INSTAGRAM, "milica.probna", "Dobar dan, da li imate slobodan termin u petak?", false);
        receive(Channel.WHATSAPP, "+38160555901", "Posle tretmana mi je lice otečeno, da li je to normalno?", false);
        receive(Channel.INSTAGRAM, "primer.nalog", "", true);
        receive(Channel.SMS, "+38160555902", "Koja je cena konsultacije?", false);
    }

    private void receive(Channel channel, String name, String text, boolean photo) {
        service.receive(new ChannelService.Incoming(channel,
                channel == Channel.INSTAGRAM ? "simulated-" + name : name, name, "demo-1", text, photo));
    }
}
