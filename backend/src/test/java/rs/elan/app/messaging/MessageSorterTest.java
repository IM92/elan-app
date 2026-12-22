package rs.elan.app.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import rs.elan.app.integrations.ChatAssistant.Category;

class MessageSorterTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Dobar dan, da li imate slobodan termin u petak? | BOOKING
            Can I book an appointment for Friday?           | BOOKING
            Хочу записаться на консультацию                 | BOOKING
            Хочу записатися на консультацію                 | BOOKING
            Скільки коштує ботокс?                          | GENERAL
            Дякую!                                          | GENERAL
            Koja je cena botoksa?                           | GENERAL
            Hvala Vam puno! 😊                              | GENERAL
            Nezadovoljna sam uslugom                        | COMPLAINT
            """)
    void clearMessagesAreSorted(String text, Category category) {
        assertThat(MessageSorter.sort(text, false)).isEqualTo(category);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Imam zakazan termin, a lice mi je otečeno
            Da li smem na tretman ako pijem lekove za pritisak? Koja je cena?
            Zakazala bih, ali mi je lice crveno
            Hvala, ali nešto me peče
            Nešto mi se desilo sa licem
            Is this treatment safe for me? What is the price?
            Можно ли записаться при диабете?
            Чи можна записатися при діабеті?
            Хочу записатися, але обличчя набрякло
            Записалася, але приймаю ліки
            Скільки коштує, якщо я вагітна?
            Хочу скасувати запис, шкіра почервоніла
            ???zašto
            """)
    void anythingElseIsForTheDoctor(String text) {
        assertThat(MessageSorter.sort(text, false)).isEqualTo(Category.MEDICAL);
    }

    @Test
    void photosAndLongMessagesAreForTheDoctor() {
        assertThat(MessageSorter.sort("Hvala", true)).isEqualTo(Category.MEDICAL);
        assertThat(MessageSorter.sort("Zakazala bih termin " + "i ".repeat(100), false)).isEqualTo(Category.MEDICAL);
    }
}
