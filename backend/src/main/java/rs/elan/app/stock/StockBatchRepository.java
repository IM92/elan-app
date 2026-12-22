package rs.elan.app.stock;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface StockBatchRepository extends JpaRepository<StockBatch, Long> {

    /** What expires first comes first. */
    @Query("SELECT b FROM StockBatch b WHERE b.quantity > 0 ORDER BY b.expiresOn NULLS LAST, b.id")
    List<StockBatch> findRemaining();

    @Query("SELECT b FROM StockBatch b WHERE b.itemId = :itemId AND b.quantity > 0 ORDER BY b.expiresOn NULLS LAST, b.id")
    List<StockBatch> findRemainingOf(long itemId);
}
