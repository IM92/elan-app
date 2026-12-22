package rs.elan.app.audit;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/audit")
@PreAuthorize("hasRole('ADMIN')")
class AuditController {

    record AuditEntry(long id, Instant occurredAt,
            @Schema(types = {"integer", "null"}, description = "Null when the system made the change") Long actorId,
            AuditLog.Action action, AuditLog.EntityType entityType, long entityId, Map<String, Change> changes) {

        static AuditEntry of(AuditLog log) {
            return new AuditEntry(log.getId(), log.getOccurredAt(), log.getActorId(), log.getAction(),
                    log.getEntityType(), log.getEntityId(), log.getChanges());
        }
    }

    record AuditPage(List<AuditEntry> entries, int page, int totalPages) {
    }

    private final AuditService service;

    AuditController(AuditService service) {
        this.service = service;
    }

    @GetMapping
    AuditPage list(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(100) int size) {
        Page<AuditLog> result = service.newestFirst(page, size);
        return new AuditPage(result.map(AuditEntry::of).getContent(), page, result.getTotalPages());
    }
}
