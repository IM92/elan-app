package rs.elan.app.audit;

import java.time.Clock;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import rs.elan.app.common.CurrentUser;

@Service
public class AuditService {

    private final AuditLogRepository repository;
    private final Clock clock;

    AuditService(AuditLogRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** Must run inside the transaction that makes the change, so neither is saved without the other. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(AuditLog.Action action, AuditLog.EntityType entityType, Long entityId,
            Map<String, Change> changes) {
        save(CurrentUser.id().orElse(null), action, entityType, entityId, changes);
    }

    /** For changes nobody asked for, even when a user's request happened to trigger them. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordBySystem(AuditLog.Action action, AuditLog.EntityType entityType, Long entityId,
            Map<String, Change> changes) {
        save(null, action, entityType, entityId, changes);
    }

    private void save(Long actorId, AuditLog.Action action, AuditLog.EntityType entityType, Long entityId,
            Map<String, Change> changes) {
        repository.save(new AuditLog(clock.instant(), actorId, action, entityType, entityId, changes));
    }

    @Transactional(readOnly = true)
    Page<AuditLog> newestFirst(int page, int size) {
        return repository.findAll(PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id")));
    }
}
