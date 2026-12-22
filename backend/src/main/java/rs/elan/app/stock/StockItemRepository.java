package rs.elan.app.stock;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

interface StockItemRepository extends JpaRepository<StockItem, Long> {

    List<StockItem> findAllByOrderByName();

    /** Until the transaction ends, nobody else can change the quantities of this item. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<StockItem> findLockedById(Long id);
}
