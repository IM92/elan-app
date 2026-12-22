package rs.elan.app.scheduling;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import rs.elan.app.clients.ClientService;
import rs.elan.app.clients.Language;
import rs.elan.app.common.ApiException;
import rs.elan.app.common.RateLimiter;
import rs.elan.app.integrations.CaptchaVerifier;
import rs.elan.app.scheduling.ClientBooking.FreeSlot;
import rs.elan.app.scheduling.ClientBooking.TreatmentInfo;

/** The clinic's home page. Open to anyone on the internet; booking only once the clinic is open, or in a preview. */
@RestController
@RequestMapping("/api/public/website")
class WebsiteController {

    /** {@code bookingPreview} is true where the calendar can be tried out before the clinic opens. */
    record WebsiteInfo(boolean bookingOpen, boolean bookingPreview, List<TreatmentInfo> treatments) {
    }

    record WebsiteBookingRequest(
            @NotNull(message = "{validation.required}") Long treatmentId,
            @NotNull(message = "{validation.required}") Long staffId,
            @NotNull(message = "{validation.required}") Instant startsAt,
            @NotBlank(message = "{validation.required}")
            @Size(max = 100, message = "{validation.too-long}") String firstName,
            @NotBlank(message = "{validation.required}")
            @Size(max = 100, message = "{validation.too-long}") String lastName,
            @NotBlank(message = "{validation.required}") String phone,
            @NotNull(message = "{validation.required}") Language language,
            @Schema(description = "True only when the visitor has ticked it; left out means no") Boolean reminderConsent,
            @Size(max = 4000, message = "{validation.too-long}") String captchaToken) {
    }

    /** Without an id, because the page cannot do anything with the appointment afterwards. */
    record WebsiteBooked(String treatmentName, String staffName, Instant startsAt) {
    }

    private final ClientBooking booking;
    private final CaptchaVerifier captcha;
    private final boolean bookingOpen;
    private final boolean bookingPreview;
    private final RateLimiter searches;
    private final RateLimiter bookings;

    WebsiteController(ClientBooking booking, CaptchaVerifier captcha,
            @Value("${elan.booking-open}") boolean bookingOpen,
            @Value("${elan.booking-preview}") boolean bookingPreview, Clock clock) {
        this.booking = booking;
        this.captcha = captcha;
        this.bookingOpen = bookingOpen;
        this.bookingPreview = bookingPreview && !bookingOpen;
        this.searches = new RateLimiter(60, Duration.ofMinutes(1), clock);
        this.bookings = new RateLimiter(10, Duration.ofHours(1), clock);
    }

    @GetMapping
    WebsiteInfo info() {
        return new WebsiteInfo(bookingOpen, bookingPreview, booking.treatments());
    }

    @GetMapping("/slots")
    List<FreeSlot> slots(@RequestParam long treatmentId, @RequestParam LocalDate from, @RequestParam LocalDate to,
            HttpServletRequest request) {
        requireOpen();
        searches.check(request.getRemoteAddr());
        return booking.freeSlots(treatmentId, from, to);
    }

    @PostMapping("/bookings")
    @ResponseStatus(HttpStatus.CREATED)
    WebsiteBooked book(@Valid @RequestBody WebsiteBookingRequest body, HttpServletRequest request) {
        requireOpen();
        String phone = ClientService.normalizePhone(body.phone());
        // Only complete forms count, so that a visitor who corrects a mistake is not locked out.
        bookings.check(request.getRemoteAddr());
        if (!captcha.isHuman(body.captchaToken())) {
            throw ApiException.invalidField("captchaToken", "validation.captcha");
        }
        var booked = booking.book(body.firstName(), body.lastName(), phone, body.language(),
                Boolean.TRUE.equals(body.reminderConsent()), body.treatmentId(), body.staffId(), body.startsAt(), AppointmentSource.WEB);
        return new WebsiteBooked(booked.treatmentName(), booked.staffName(), booked.startsAt());
    }

    private void requireOpen() {
        if (!bookingOpen && !bookingPreview) {
            throw ApiException.notFound();
        }
    }
}
