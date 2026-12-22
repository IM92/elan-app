package rs.elan.app.integrations;

import java.time.LocalDate;
import java.util.List;
import rs.elan.app.integrations.ChatAssistant.Context;
import rs.elan.app.integrations.ChatAssistant.Turn;

/** Suggests an answer that a staff member then changes, approves and sends. It cannot do anything itself. */
public interface ReplyDraftService {

    /** The only thing it can look up. Returns a text for the AI to read. */
    interface FreeSlots {

        String find(long treatmentId, LocalDate from, LocalDate to);
    }

    /**
     * @param conversation without medical messages, ending with the client's
     * @throws ChatAssistant.UnavailableException when no usable answer came back
     */
    String draft(List<Turn> conversation, Context context, FreeSlots freeSlots);
}
