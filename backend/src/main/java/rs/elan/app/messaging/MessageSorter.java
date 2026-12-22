package rs.elan.app.messaging;

import java.util.Locale;
import java.util.regex.Pattern;
import rs.elan.app.integrations.ChatAssistant.Category;

/**
 * Sorts messages from outside the website by their words alone, because no message from there may go to an AI
 * provider yet. Everything that is not clearly harmless counts as medical; a person can correct that later.
 */
final class MessageSorter {

    /** In a longer message one harmless word says too little about the rest. */
    private static final int LONGEST_CLEAR = 160;

    /** Not medical by themselves, but reason enough to let a doctor look. */
    private static final Pattern CAUTION = MedicalWords.words("""
            crven\\p{L}*|pe[cč]e|peckanj\\p{L}*|smem|bezbedn\\p{L}*|terapij\\p{L}*|pijem|uzimam|bolest\\p{L}*|dijabet\\p{L}*
            |pritis\\p{L}*|operacij\\p{L}*|operisan\\p{L}*|o[zž]ilj\\p{L}*|kvr[zž]ic\\p{L}*|reakcij\\p{L}*|(posle|nakon) tretmana
            |pojavi\\p{L}*|zabrinut\\p{L}*|hitno|za mene|preporu[cč]\\p{L}*
            |red|redness|burn\\p{L}*|safe|suitable|diabet\\p{L}*|surger\\p{L}*|lumps?|worr\\p{L}*|reaction\\p{L}*|urgent\\p{L}*
            |after (the|my) treatment|recommend\\p{L}*|for me
            |красн\\p{L}*|жж[её]т|безопасн\\p{L}*|после процедур\\p{L}*|можно ли|диабет\\p{L}*|операци\\p{L}*|шишк\\p{L}*
            |реакци\\p{L}*|срочно|болезн\\p{L}*|посоветуйте|мне подойд[её]т
            |червон\\p{L}*|почервон\\p{L}*|пече|печі\\p{L}*|безпечн\\p{L}*|небезпечн\\p{L}*|після процедур\\p{L}*|чи можна|мені можна
            |діабет\\p{L}*|операці\\p{L}*|ущільнен\\p{L}*|реакці\\p{L}*|терміново|хвор\\p{L}*|порад\\p{L}*|приймаю|тиск\\p{L}*
            |мені підійде|хвилю[юєв]\\p{L}*""");

    private static final Pattern COMPLAINT = MedicalWords.words("""
            [zž]alb\\p{L}*|nezadovolj\\p{L}*|reklamacij\\p{L}*|vratite novac|complain\\p{L}*|refund|unhappy|жалоб\\p{L}*
            |недоволь\\p{L}*|верните деньги
            |скарг\\p{L}*|незадоволен\\p{L}*|поверніть гроші""");

    private static final Pattern BOOKING = MedicalWords.words("""
            termin\\p{L}*|zaka[zž]\\p{L}*|rezerv\\p{L}*|otka[zž]\\p{L}*|appointments?|book|booking|reschedule|cancel
            |запис\\p{L}*|отменить|перенести|скасувати""");

    private static final Pattern GENERAL = MedicalWords.words("""
            cen(a|e|u|i)|cenovnik\\p{L}*|ko[sš]ta|adres\\p{L}*|radno vreme|parking|prices?|cost|address|opening hours
            |цен(а|ы|у)|стоит|стоимость|адрес|цін(а|и|у)|кошту(є|ють)|вартість|адреса""");

    /** Only when there is nothing else in the message. */
    private static final Pattern COURTESY = Pattern.compile("(" + """
            dobar dan|dobro ve[cč]e|dobro jutro|zdravo|[cć]ao|pozdrav|hvala( vam)?( puno)?|va[zž]i|u redu|ok|hello|hi
            |good (morning|afternoon|evening)|thanks|thank you|okay|здравствуйте|добрый день|спасибо
            |вітаю|добрий (день|вечір|ранок)|доброго дня|дякую"""
            .replaceAll("\\s*\\n\\s*", "") + "|[\\s\\p{P}\\p{So}])+");

    private MessageSorter() {
    }

    static Category sort(String text, boolean photo) {
        String lower = text.toLowerCase(Locale.ROOT);
        if (photo || lower.length() > LONGEST_CLEAR || MedicalWords.in(lower)
                || CAUTION.matcher(lower).find()) {
            return Category.MEDICAL;
        }
        if (COMPLAINT.matcher(lower).find()) {
            return Category.COMPLAINT;
        }
        if (BOOKING.matcher(lower).find()) {
            return Category.BOOKING;
        }
        if (GENERAL.matcher(lower).find() || COURTESY.matcher(lower).matches()) {
            return Category.GENERAL;
        }
        return Category.MEDICAL;
    }
}
