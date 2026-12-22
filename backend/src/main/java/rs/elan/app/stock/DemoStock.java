package rs.elan.app.stock;

import java.time.LocalDate;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import rs.elan.app.common.ClinicTime;

/** Invented supplies for local development, one for each kind of alert. */
@Component
@Profile("demo")
class DemoStock implements ApplicationRunner {

    private final StockItemRepository items;
    private final StockService service;

    DemoStock(StockItemRepository items, StockService service) {
        this.items = items;
        this.service = service;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (items.count() > 0) {
            return;
        }
        LocalDate today = LocalDate.now(ClinicTime.ZONE);
        long gloves = service.create("Demo rukavice", "kutija", 5).item().getId();
        service.receive(gloves, 20, null);
        long needles = service.create("Demo igle", "komad", 50).item().getId();
        service.receive(needles, 40, today.plusYears(2));
        long cream = service.create("Demo krema za negu", "tuba", 2).item().getId();
        service.receive(cream, 3, today.plusDays(12));
        service.receive(cream, 6, today.plusMonths(8));
        service.receive(cream, 1, today.minusDays(3));
    }
}
