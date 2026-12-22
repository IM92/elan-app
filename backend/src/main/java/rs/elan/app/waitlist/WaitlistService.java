package rs.elan.app.waitlist;

import static rs.elan.app.waitlist.WaitlistEntry.Status.BOOKED;
import static rs.elan.app.waitlist.WaitlistEntry.Status.CLOSED;
import static rs.elan.app.waitlist.WaitlistEntry.Status.CONTACTED;
import static rs.elan.app.waitlist.WaitlistEntry.Status.NEW;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rs.elan.app.audit.AuditLog.Action;
import rs.elan.app.audit.AuditLog.EntityType;
import rs.elan.app.audit.AuditService;
import rs.elan.app.audit.Change;
import rs.elan.app.clients.ClientService;
import rs.elan.app.common.ApiException;
import rs.elan.app.scheduling.CatalogService;
import rs.elan.app.scheduling.Treatment;

@Service
@Transactional
class WaitlistService {

    private static final List<WaitlistEntry.Status> OPEN = List.of(NEW, CONTACTED);

    private final WaitlistRepository repository;
    private final ClientService clients;
    private final CatalogService catalog;
    private final AuditService audit;
    private final Clock clock;

    WaitlistService(WaitlistRepository repository, ClientService clients, CatalogService catalog, AuditService audit,
            Clock clock) {
        this.repository = repository;
        this.clients = clients;
        this.catalog = catalog;
        this.audit = audit;
        this.clock = clock;
    }

    /** Whoever has waited longest comes first; finished entries start with the newest. */
    @Transactional(readOnly = true)
    List<WaitlistEntry> list(boolean finished) {
        return finished ? repository.findTop100ByStatusInOrderByCreatedAtDesc(List.of(BOOKED, CLOSED))
                : repository.findAllByStatusInOrderByCreatedAt(OPEN);
    }

    WaitlistEntry add(WaitlistEntry.Details details, Long treatmentId, String note) {
        return save(new WaitlistEntry(details, treatment(treatmentId), note, WaitlistEntry.Source.RECEPTION,
                clock.instant()));
    }

    /** Sending the same form twice counts once. */
    void addFromWebsite(WaitlistEntry.Details details) {
        if (!repository.existsByPhoneAndInterestAndStatusIn(details.phone(), details.interest(), OPEN)) {
            save(new WaitlistEntry(details, null, null, WaitlistEntry.Source.WEB, clock.instant()));
        }
    }

    WaitlistEntry update(long id, WaitlistEntry.Status status, Long treatmentId, String note, long version) {
        WaitlistEntry entry = find(id);
        if (entry.getVersion() != version) {
            throw new ObjectOptimisticLockingFailureException(WaitlistEntry.class, id);
        }
        return change(entry, () -> entry.update(status, treatment(treatmentId), note));
    }

    /**
     * Makes the person a client, so that they can be booked without typing anything again. {@code clientId}
     * is given when staff recognised an existing client. Doing it twice changes nothing.
     */
    WaitlistEntry connectClient(long id, Long clientId) {
        WaitlistEntry entry = find(id);
        if (!entry.isOpen()) {
            throw ApiException.conflict("error.waitlist-closed");
        }
        if (entry.getClientId() != null) {
            return entry;
        }
        long connected = clientId != null ? clients.get(clientId).getId()
                : clients.add(entry.getFirstName(), entry.getLastName(), entry.getPhone(), entry.getEmail(),
                        entry.getPreferredLanguage()).getId();
        return change(entry, () -> entry.becomeClient(connected));
    }

    WaitlistEntry markBooked(long id) {
        WaitlistEntry entry = find(id);
        return change(entry, () -> entry.changeStatus(BOOKED));
    }

    private WaitlistEntry save(WaitlistEntry entry) {
        repository.save(entry);
        audit.record(Action.CREATED, EntityType.WAITLIST_ENTRY, entry.getId(),
                Change.between(Map.of(), entry.snapshot()));
        return entry;
    }

    private WaitlistEntry change(WaitlistEntry entry, Runnable change) {
        Map<String, String> before = entry.snapshot();
        change.run();
        Map<String, Change> changes = Change.between(before, entry.snapshot());
        if (!changes.isEmpty()) {
            audit.record(Action.UPDATED, EntityType.WAITLIST_ENTRY, entry.getId(), changes);
        }
        repository.flush();
        return entry;
    }

    private Treatment treatment(Long id) {
        return id == null ? null : catalog.treatment(id);
    }

    private WaitlistEntry find(long id) {
        return repository.findById(id).orElseThrow(ApiException::notFound);
    }
}
