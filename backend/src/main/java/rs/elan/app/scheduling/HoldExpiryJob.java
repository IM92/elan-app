package rs.elan.app.scheduling;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration
@EnableScheduling
class HoldExpiryJob {

    private final BookingService bookings;

    HoldExpiryJob(BookingService bookings) {
        this.bookings = bookings;
    }

    @Scheduled(initialDelayString = "${elan.hold-expiry-interval}", fixedDelayString = "${elan.hold-expiry-interval}")
    void expireHolds() {
        bookings.expireHolds();
    }
}
