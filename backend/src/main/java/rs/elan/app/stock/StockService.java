package rs.elan.app.stock;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rs.elan.app.audit.AuditLog.Action;
import rs.elan.app.audit.AuditLog.EntityType;
import rs.elan.app.audit.AuditService;
import rs.elan.app.audit.Change;
import rs.elan.app.common.ApiException;
import rs.elan.app.common.ClinicTime;

@Service
@Transactional
class StockService {

    /** An item with what is left of its deliveries, as things stand on {@code today}. */
    record Level(StockItem item, List<StockBatch> batches, LocalDate today) {

        /** Without expired deliveries, which nobody may use. */
        int usable() {
            return usableOf(batches, today).stream().mapToInt(StockBatch::getQuantity).sum();
        }

        boolean isLow() {
            return item.isActive() && usable() <= item.getMinimum();
        }
    }

    private final StockItemRepository items;
    private final StockBatchRepository batches;
    private final AuditService audit;
    private final Clock clock;

    StockService(StockItemRepository items, StockBatchRepository batches, AuditService audit, Clock clock) {
        this.items = items;
        this.batches = batches;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    List<Level> levels() {
        Map<Long, List<StockBatch>> remaining = batches.findRemaining().stream()
                .collect(Collectors.groupingBy(StockBatch::getItemId));
        return items.findAllByOrderByName().stream()
                .map(item -> new Level(item, remaining.getOrDefault(item.getId(), List.of()), today())).toList();
    }

    Level create(String name, String unit, int minimum) {
        StockItem item = items.saveAndFlush(new StockItem(name, unit, minimum));
        audit.record(Action.CREATED, EntityType.STOCK_ITEM, item.getId(), Change.between(Map.of(), item.snapshot()));
        return levelOf(item);
    }

    Level update(long id, String name, String unit, int minimum, boolean active, long version) {
        StockItem item = lock(id);
        checkVersion(item.getVersion(), version, StockItem.class, id);
        Map<String, String> before = item.snapshot();
        item.update(name, unit, minimum, active);
        items.flush();
        recordChange(EntityType.STOCK_ITEM, id, before, item.snapshot());
        return levelOf(item);
    }

    Level receive(long itemId, int quantity, LocalDate expiresOn) {
        StockItem item = lock(itemId);
        if (!item.isActive()) {
            throw ApiException.conflict("error.inactive");
        }
        StockBatch batch = batches.save(new StockBatch(itemId, quantity, expiresOn));
        audit.record(Action.CREATED, EntityType.STOCK_BATCH, batch.getId(),
                Change.between(Map.of(), batch.snapshot()));
        return levelOf(item);
    }

    /** Takes from the deliveries that expire first and never from expired ones. */
    Level use(long itemId, int quantity) {
        StockItem item = lock(itemId);
        int left = quantity;
        for (StockBatch batch : usableOf(batches.findRemainingOf(itemId), today())) {
            int taken = Math.min(left, batch.getQuantity());
            if (taken > 0) {
                change(batch, batch.getQuantity() - taken, batch.getExpiresOn());
                left -= taken;
            }
        }
        if (left > 0) {
            throw ApiException.conflict("error.not-enough-stock");
        }
        return levelOf(item);
    }

    /** For corrections after counting and for throwing things away. */
    Level correct(long batchId, int quantity, LocalDate expiresOn, long version) {
        StockBatch batch = batches.findById(batchId).orElseThrow(ApiException::notFound);
        StockItem item = lock(batch.getItemId());
        checkVersion(batch.getVersion(), version, StockBatch.class, batchId);
        change(batch, quantity, expiresOn);
        return levelOf(item);
    }

    private void change(StockBatch batch, int quantity, LocalDate expiresOn) {
        Map<String, String> before = batch.snapshot();
        batch.update(quantity, expiresOn);
        recordChange(EntityType.STOCK_BATCH, batch.getId(), before, batch.snapshot());
    }

    private void recordChange(EntityType type, long id, Map<String, String> before, Map<String, String> after) {
        Map<String, Change> changes = Change.between(before, after);
        if (!changes.isEmpty()) {
            audit.record(Action.UPDATED, type, id, changes);
        }
    }

    private Level levelOf(StockItem item) {
        batches.flush();
        return new Level(item, batches.findRemainingOf(item.getId()), today());
    }

    private static List<StockBatch> usableOf(List<StockBatch> batches, LocalDate today) {
        return batches.stream().filter(batch -> batch.expiry(today) != StockBatch.Expiry.EXPIRED).toList();
    }

    private StockItem lock(long id) {
        return items.findLockedById(id).orElseThrow(ApiException::notFound);
    }

    private LocalDate today() {
        return ClinicTime.dayOf(clock.instant());
    }

    private static void checkVersion(long current, long expected, Class<?> type, long id) {
        if (current != expected) {
            throw new ObjectOptimisticLockingFailureException(type, id);
        }
    }
}
