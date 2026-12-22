package rs.elan.app.messaging;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import rs.elan.app.clients.Language;

/**
 * Obvious medical words, checked before the AI is asked. They only ever add caution: a message without
 * them is still assessed. Words that also occur in ordinary booking messages ("bolje", "lekar") must not match.
 */
final class MedicalWords {

    private static final Map<Language, Pattern> WORDS = Map.of(
            Language.sr, words("""
                    bol|bola|bolu|bolom|bolovi|bolove|bolova|boli|bole|bolelo|bolela|bolno|bolna|otok\\p{L}*|ote[kčc]\\p{L}*
                    |alergi\\p{L}*|trudn\\p{L}*|doj(im|enj\\p{L}*|ilj\\p{L}*)|lek|lekov(a|e|i|ima)|antibioti\\p{L}*
                    |infekcij\\p{L}*|upal(a|e|i|u|om|jen\\p{L}*)|gnoj\\p{L}*|krvar\\p{L}*|modric\\p{L}*|osip\\p{L}*
                    |svrab\\p{L}*|svrbi|simptom\\p{L}*|nuspojav\\p{L}*|temperatur\\p{L}*
                    |бол|боли|боле|оток\\p{L}*|алергиј\\p{L}*|трудн[аое]ћ?\\p{L}*|дојим|лек|лекове|инфекциј\\p{L}*"""),
            Language.en, words("""
                    pain\\p{L}*|hurts?|hurting|swell\\p{L}*|swollen|allerg\\p{L}*|pregnan\\p{L}*|breastfeed\\p{L}*
                    |medication\\p{L}*|medicines?|antibiotic\\p{L}*|infect\\p{L}*|inflam\\p{L}*|bleed\\p{L}*|bruis\\p{L}*
                    |rash|itch\\p{L}*|symptom\\p{L}*|side effects?|fever"""),
            Language.ru, words("""
                    болит|болят|болело|больно|отёк\\p{L}*|отек\\p{L}*|опух\\p{L}*|аллерги\\p{L}*|беремен\\p{L}*
                    |кормлю|лекарств\\p{L}*|антибиотик\\p{L}*|инфекци\\p{L}*|воспал\\p{L}*|кровоточ\\p{L}*
                    |синяк\\p{L}*|сыпь|зуд|симптом\\p{L}*"""));

    private MedicalWords() {
    }

    /** The language of the medical word found, if there is one. */
    static Optional<Language> languageOf(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        return WORDS.entrySet().stream().filter(entry -> entry.getValue().matcher(lower).find())
                .map(Map.Entry::getKey).sorted().findFirst();
    }

    /** Matches any of the alternatives as a whole word. */
    static Pattern words(String alternatives) {
        return Pattern.compile("(?<!\\p{L})(" + alternatives.replaceAll("\\s*\\n\\s*", "") + ")(?!\\p{L})");
    }
}
