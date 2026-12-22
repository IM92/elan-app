package rs.elan.app.audit;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
public class AuditLog {

    public enum Action { CREATED, UPDATED, PASSWORD_CHANGED }

    public enum EntityType { STAFF, CLIENT, APPOINTMENT, SAME_DAY_APPROVAL, MESSAGE, WAITLIST_ENTRY, STOCK_ITEM, STOCK_BATCH }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Instant occurredAt;

    private Long actorId;

    @Enumerated(EnumType.STRING)
    private Action action;

    @Enumerated(EnumType.STRING)
    private EntityType entityType;

    private Long entityId;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Change> changes;

    protected AuditLog() {
    }

    AuditLog(Instant occurredAt, Long actorId, Action action, EntityType entityType, Long entityId,
            Map<String, Change> changes) {
        this.occurredAt = occurredAt;
        this.actorId = actorId;
        this.action = action;
        this.entityType = entityType;
        this.entityId = entityId;
        this.changes = changes;
    }

    public Long getId() {
        return id;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public Long getActorId() {
        return actorId;
    }

    public Action getAction() {
        return action;
    }

    public EntityType getEntityType() {
        return entityType;
    }

    public Long getEntityId() {
        return entityId;
    }

    public Map<String, Change> getChanges() {
        return changes;
    }
}
