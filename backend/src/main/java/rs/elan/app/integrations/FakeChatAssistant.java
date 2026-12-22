package rs.elan.app.integrations;

import java.util.List;
import rs.elan.app.clients.Language;

/** Stands in when no AI key is set, so that the chat page still opens. It cannot book. */
class FakeChatAssistant implements ChatAssistant {

    @Override
    public Assessment assess(List<Turn> conversation) {
        return new Assessment(Category.GENERAL, Language.sr);
    }

    @Override
    public String reply(List<Turn> conversation, Context context, Tools tools) {
        return "Chatbot nije povezan sa AI servisom. Upišite ANTHROPIC_API_KEY u .env i ponovo pokrenite aplikaciju.";
    }
}
