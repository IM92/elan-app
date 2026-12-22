package rs.elan.app.waitlist;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.time.Duration;
import java.util.Locale;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import rs.elan.app.clients.ClientService;
import rs.elan.app.clients.Language;
import rs.elan.app.common.ApiException;
import rs.elan.app.common.RateLimiter;
import rs.elan.app.integrations.CaptchaVerifier;

/** The waitlist form on the clinic's website. Open to anyone on the internet. */
@RestController
@RequestMapping("/api/public/waitlist")
class WaitlistFormController {

    record WaitlistFormRequest(
            @NotBlank(message = "{validation.required}")
            @Size(max = 100, message = "{validation.too-long}") String firstName,
            @NotBlank(message = "{validation.required}")
            @Size(max = 100, message = "{validation.too-long}") String lastName,
            @NotBlank(message = "{validation.required}") String phone,
            @Email(message = "{validation.email}")
            @Size(max = 254, message = "{validation.too-long}") String email,
            @NotNull(message = "{validation.required}") Language language,
            @NotBlank(message = "{validation.required}")
            @Size(max = 200, message = "{validation.too-long}") String interest,
            @AssertTrue(message = "{validation.contact-consent}") boolean contactConsent,
            @Size(max = 4000, message = "{validation.too-long}") String captchaToken) {
    }

    /** A text for the visitor, in the language of the form. */
    record WaitlistFormReceived(String message) {
    }

    private final WaitlistService service;
    private final CaptchaVerifier captcha;
    private final MessageSource messages;
    private final RateLimiter limiter;

    WaitlistFormController(WaitlistService service, CaptchaVerifier captcha, MessageSource messages, Clock clock) {
        this.service = service;
        this.captcha = captcha;
        this.messages = messages;
        this.limiter = new RateLimiter(5, Duration.ofHours(1), clock);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    WaitlistFormReceived submit(@Valid @RequestBody WaitlistFormRequest form, HttpServletRequest request) {
        String phone = ClientService.normalizePhone(form.phone());
        // Only complete forms count, so that a visitor who corrects a mistake is not locked out.
        limiter.check(request.getRemoteAddr());
        if (!captcha.isHuman(form.captchaToken())) {
            throw ApiException.invalidField("captchaToken", "validation.captcha");
        }
        service.addFromWebsite(new WaitlistEntry.Details(form.firstName().strip(), form.lastName().strip(), phone,
                WaitlistController.blankToNull(form.email()), form.language(), form.interest().strip()));
        return new WaitlistFormReceived(
                messages.getMessage("waitlist.received", null, Locale.of(form.language().name())));
    }
}
