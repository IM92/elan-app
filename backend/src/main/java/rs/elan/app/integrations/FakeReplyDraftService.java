package rs.elan.app.integrations;

import java.util.List;
import rs.elan.app.integrations.ChatAssistant.Context;
import rs.elan.app.integrations.ChatAssistant.Turn;

/** Stands in when no AI key is set, so that the way from a suggestion to a sent answer can be tried. */
class FakeReplyDraftService implements ReplyDraftService {

    @Override
    public String draft(List<Turn> conversation, Context context, FreeSlots freeSlots) {
        return "Dobar dan, hvala Vam na poruci. [Probni predlog: upišite odgovor, jer AI servis nije povezan.]";
    }
}
