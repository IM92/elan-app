package rs.elan.app.clients;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;
import rs.elan.app.common.ClinicTime;

/** The fixed texts for clients (client-texts*.properties), with days and times as each language writes them. */
@Component
public class ClientTexts {

    private final MessageSource texts;

    ClientTexts(MessageSource texts) {
        this.texts = texts;
    }

    public String text(String key, Language language, Object... values) {
        return texts.getMessage(key, values, Locale.of(language.name()));
    }

    /** For example "sreda, 23. decembar". */
    public String day(Instant instant, Language language) {
        Locale locale = language == Language.sr ? Locale.forLanguageTag("sr-Latn") : Locale.of(language.name());
        return instant.atZone(ClinicTime.ZONE)
                .format(DateTimeFormatter.ofPattern(text("reminder.day-format", language), locale));
    }

    public String time(Instant instant) {
        return instant.atZone(ClinicTime.ZONE).format(DateTimeFormatter.ofPattern("HH:mm"));
    }
}
