package rs.elan.app.clients;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/clients")
@PreAuthorize("hasAnyRole('ADMIN', 'RECEPTION')")
class ClientController {

    record ClientDetailsRequest(
            @NotBlank(message = "{validation.required}")
            @Size(max = 100, message = "{validation.too-long}") String firstName,
            @NotBlank(message = "{validation.required}")
            @Size(max = 100, message = "{validation.too-long}") String lastName,
            String phone,
            String instagram,
            @Email(message = "{validation.email}")
            @Size(max = 254, message = "{validation.too-long}") String email,
            @Schema(description = "Serbian when left out") Language preferredLanguage,
            // Required, so that a forgotten field can never withdraw a consent.
            @NotNull(message = "{validation.required}") Boolean reminderConsent,
            @NotNull(message = "{validation.required}") Boolean marketingConsent) {

        Client.Details cleaned() {
            return new Client.Details(firstName.strip(), lastName.strip(), ClientService.normalizePhone(phone),
                    ClientService.normalizeInstagram(instagram), email == null || email.isBlank() ? null : email.strip(),
                    preferredLanguage == null ? Language.sr : preferredLanguage, reminderConsent, marketingConsent);
        }
    }

    record UpdateClientRequest(@NotNull(message = "{validation.required}") @Valid ClientDetailsRequest client,
            @NotNull(message = "{validation.required}") Long version) {
    }

    record SearchClientsRequest(@NotBlank(message = "{validation.required}")
            @Size(max = 100, message = "{validation.too-long}") String text) {
    }

    record ClientResponse(long id, String firstName, String lastName,
            @Schema(types = {"string", "null"}) String phone,
            @Schema(types = {"string", "null"}) String instagram,
            @Schema(types = {"string", "null"}) String email,
            Language preferredLanguage,
            @Schema(types = {"string", "null"}) Instant reminderConsentAt,
            @Schema(types = {"string", "null"}) Instant marketingConsentAt,
            long version) {

        static ClientResponse of(Client client) {
            return new ClientResponse(client.getId(), client.getFirstName(), client.getLastName(), client.getPhone(),
                    client.getInstagram(), client.getEmail(), client.getPreferredLanguage(),
                    client.getReminderConsentAt(), client.getMarketingConsentAt(), client.getVersion());
        }
    }

    private final ClientService service;

    ClientController(ClientService service) {
        this.service = service;
    }

    /** A POST, because names and phone numbers in a URL would end up in access logs. */
    @PostMapping("/search")
    List<ClientResponse> search(@Valid @RequestBody SearchClientsRequest request) {
        return service.search(request.text()).stream().map(ClientResponse::of).toList();
    }

    @GetMapping("/{id}")
    ClientResponse get(@PathVariable long id) {
        return ClientResponse.of(service.get(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ClientResponse create(@Valid @RequestBody ClientDetailsRequest request) {
        return ClientResponse.of(service.create(request.cleaned()));
    }

    @PutMapping("/{id}")
    ClientResponse update(@PathVariable long id, @Valid @RequestBody UpdateClientRequest request) {
        return ClientResponse.of(service.update(id, request.client().cleaned(), request.version()));
    }
}
