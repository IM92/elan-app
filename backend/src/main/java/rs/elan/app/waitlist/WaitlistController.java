package rs.elan.app.waitlist;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import rs.elan.app.clients.ClientService;
import rs.elan.app.clients.Language;

@RestController
@RequestMapping("/api/waitlist")
@PreAuthorize("hasAnyRole('ADMIN', 'RECEPTION')")
class WaitlistController {

    record NewWaitlistEntryRequest(
            @NotBlank(message = "{validation.required}")
            @Size(max = 100, message = "{validation.too-long}") String firstName,
            @NotBlank(message = "{validation.required}")
            @Size(max = 100, message = "{validation.too-long}") String lastName,
            @NotBlank(message = "{validation.required}") String phone,
            @Email(message = "{validation.email}")
            @Size(max = 254, message = "{validation.too-long}") String email,
            @NotNull(message = "{validation.required}") Language preferredLanguage,
            @NotBlank(message = "{validation.required}")
            @Size(max = 200, message = "{validation.too-long}") String interest,
            Long treatmentId,
            @Size(max = 1000, message = "{validation.too-long}") String note,
            @AssertTrue(message = "{validation.contact-consent}") boolean contactConsent) {

        WaitlistEntry.Details cleaned() {
            return new WaitlistEntry.Details(firstName.strip(), lastName.strip(), ClientService.normalizePhone(phone),
                    blankToNull(email), preferredLanguage, interest.strip());
        }
    }

    record UpdateWaitlistEntryRequest(
            @NotNull(message = "{validation.required}") WaitlistEntry.Status status,
            Long treatmentId,
            @Size(max = 1000, message = "{validation.too-long}") String note,
            @NotNull(message = "{validation.required}") Long version) {
    }

    record ConnectClientRequest(
            @Schema(description = "An existing client; left out to add a new one") Long clientId) {
    }

    record WaitlistEntryResponse(long id, String firstName, String lastName, String phone,
            @Schema(types = {"string", "null"}) String email,
            Language preferredLanguage, String interest,
            @Schema(types = {"integer", "null"}) Long treatmentId,
            @Schema(types = {"string", "null"}) String treatmentName,
            WaitlistEntry.Source source, WaitlistEntry.Status status,
            @Schema(types = {"string", "null"}) String note,
            @Schema(types = {"integer", "null"}) Long clientId,
            Instant createdAt, long version) {

        static WaitlistEntryResponse of(WaitlistEntry e) {
            return new WaitlistEntryResponse(e.getId(), e.getFirstName(), e.getLastName(), e.getPhone(), e.getEmail(),
                    e.getPreferredLanguage(), e.getInterest(),
                    e.getTreatment() == null ? null : e.getTreatment().getId(),
                    e.getTreatment() == null ? null : e.getTreatment().getName(),
                    e.getSource(), e.getStatus(), e.getNote(), e.getClientId(), e.getCreatedAt(), e.getVersion());
        }
    }

    private final WaitlistService service;

    WaitlistController(WaitlistService service) {
        this.service = service;
    }

    @GetMapping
    List<WaitlistEntryResponse> waitlist(@RequestParam(defaultValue = "false") boolean finished) {
        return service.list(finished).stream().map(WaitlistEntryResponse::of).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    WaitlistEntryResponse add(@Valid @RequestBody NewWaitlistEntryRequest request) {
        return WaitlistEntryResponse.of(
                service.add(request.cleaned(), request.treatmentId(), blankToNull(request.note())));
    }

    @PutMapping("/{id}")
    WaitlistEntryResponse update(@PathVariable long id, @Valid @RequestBody UpdateWaitlistEntryRequest request) {
        return WaitlistEntryResponse.of(service.update(id, request.status(), request.treatmentId(),
                blankToNull(request.note()), request.version()));
    }

    @PostMapping("/{id}/client")
    WaitlistEntryResponse connectClient(@PathVariable long id, @RequestBody ConnectClientRequest request) {
        return WaitlistEntryResponse.of(service.connectClient(id, request.clientId()));
    }

    @PostMapping("/{id}/booked")
    WaitlistEntryResponse markBooked(@PathVariable long id) {
        return WaitlistEntryResponse.of(service.markBooked(id));
    }

    static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
