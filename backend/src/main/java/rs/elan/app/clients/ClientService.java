package rs.elan.app.clients;

import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rs.elan.app.audit.AuditLog.Action;
import rs.elan.app.audit.AuditLog.EntityType;
import rs.elan.app.audit.AuditService;
import rs.elan.app.audit.Change;
import rs.elan.app.common.ApiException;

@Service
public class ClientService {

    private final ClientRepository repository;
    private final AuditService audit;
    private final Clock clock;

    ClientService(ClientRepository repository, AuditService audit, Clock clock) {
        this.repository = repository;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Client get(long id) {
        return repository.findById(id).orElseThrow(ApiException::notFound);
    }

    /** Empty as well when several clients have the same account, because then nobody knows who is writing. */
    @Transactional(readOnly = true)
    public Optional<Client> findByInstagram(String handle) {
        return onlyOne(repository.findAllByInstagram(
                handle.strip().replaceFirst("^@", "").toLowerCase(Locale.ROOT)));
    }

    /** Empty as well when several clients share the number, such as a mother and a daughter. */
    @Transactional(readOnly = true)
    public Optional<Client> findByPhone(String normalized) {
        return onlyOne(repository.findAllByPhone(normalized));
    }

    private static Optional<Client> onlyOne(List<Client> found) {
        return found.size() == 1 ? Optional.of(found.getFirst()) : Optional.empty();
    }

    @Transactional(readOnly = true)
    List<Client> search(String text) {
        String digits = text.replaceAll("[\\s()/+-]", "");
        // Local "060…" and international "+38160…" both contain "60…".
        digits = digits.matches("\\d{3,}") ? digits.replaceFirst("^0+", "") : "";
        return repository.search(text.strip().replaceFirst("^@", ""), digits);
    }

    @Transactional
    Client create(Client.Details details) {
        Client client = repository.save(new Client(details, clock.instant()));
        audit.record(Action.CREATED, EntityType.CLIENT, client.getId(), Change.between(Map.of(), client.snapshot()));
        return client;
    }

    /**
     * For someone who writes to us without being known. Empty when the phone number already belongs to a
     * client: anybody can type a number, so only staff may connect it with an existing person.
     *
     * @param reminderConsent true only when the person has said so themselves
     */
    @Transactional
    public Optional<Client> register(String firstName, String lastName, String phone, Language language,
            boolean reminderConsent) {
        String normalized = normalizePhone(phone);
        if (normalized == null) {
            throw ApiException.invalidField("phone", "validation.phone");
        }
        if (repository.existsByPhone(normalized)) {
            return Optional.empty();
        }
        return Optional.of(create(new Client.Details(requireName("firstName", firstName),
                requireName("lastName", lastName), normalized, null, null, language, reminderConsent, false)));
    }

    /** Without any consent: agreeing to one thing elsewhere does not cover reminders or marketing. */
    @Transactional
    public Client add(String firstName, String lastName, String phone, String email, Language language) {
        return create(new Client.Details(requireName("firstName", firstName), requireName("lastName", lastName),
                normalizePhone(phone), null, email, language, false, false));
    }

    /** For the client's own answer, in either direction. */
    @Transactional
    public void setReminderConsent(long id, boolean given) {
        Client client = get(id);
        update(id, new Client.Details(client.getFirstName(), client.getLastName(), client.getPhone(),
                client.getInstagram(), client.getEmail(), client.getPreferredLanguage(), given,
                client.getMarketingConsentAt() != null), client.getVersion());
    }

    private static String requireName(String field, String name) {
        if (name == null || name.isBlank()) {
            throw ApiException.invalidField(field, "validation.required");
        }
        if (name.strip().length() > 100) {
            throw ApiException.invalidField(field, "validation.too-long");
        }
        return name.strip();
    }

    @Transactional
    Client update(long id, Client.Details details, long version) {
        Client client = get(id);
        if (client.getVersion() != version) {
            throw new ObjectOptimisticLockingFailureException(Client.class, id);
        }
        Map<String, String> before = client.snapshot();
        client.update(details, clock.instant());
        Map<String, Change> changes = Change.between(before, client.snapshot());
        if (!changes.isEmpty()) {
            audit.record(Action.UPDATED, EntityType.CLIENT, id, changes);
        }
        repository.flush();
        return client;
    }

    /** Stores numbers in one form, so that they can be searched and dialled. Null when blank. */
    public static String normalizePhone(String phone) {
        String compact = phone == null ? "" : phone.replaceAll("[\\s()/.-]", "");
        if (compact.isEmpty()) {
            return null;
        }
        String international = compact.startsWith("00") ? "+" + compact.substring(2)
                : compact.startsWith("0") ? "+381" + compact.substring(1)
                : compact;
        if (!international.matches("\\+[1-9]\\d{7,14}")) {
            throw ApiException.invalidField("phone", "validation.phone");
        }
        return international;
    }

    static String normalizeInstagram(String handle) {
        String compact = handle == null ? "" : handle.strip().replaceFirst("^@", "").toLowerCase(Locale.ROOT);
        if (compact.isEmpty()) {
            return null;
        }
        if (!compact.matches("[a-z0-9._]{1,30}")) {
            throw ApiException.invalidField("instagram", "validation.instagram");
        }
        return compact;
    }
}
