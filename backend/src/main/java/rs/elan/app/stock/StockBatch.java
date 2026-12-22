package rs.elan.app.stock;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/** One delivery of an item, with what is left of it. */
@Entity
class StockBatch {

    enum Expiry { FINE, SOON, EXPIRED }

    private static final int WARNING_DAYS = 30;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long itemId;

    private int quantity;

    /** The last day of use; null when it does not expire. */
    private LocalDate expiresOn;

    @Version
    private long version;

    protected StockBatch() {
    }

    StockBatch(Long itemId, int quantity, LocalDate expiresOn) {
        this.itemId = itemId;
        update(quantity, expiresOn);
    }

    final void update(int quantity, LocalDate expiresOn) {
        this.quantity = quantity;
        this.expiresOn = expiresOn;
    }

    Expiry expiry(LocalDate today) {
        if (expiresOn == null || expiresOn.isAfter(today.plusDays(WARNING_DAYS))) {
            return Expiry.FINE;
        }
        return expiresOn.isBefore(today) ? Expiry.EXPIRED : Expiry.SOON;
    }

    Map<String, String> snapshot() {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("itemId", itemId.toString());
        fields.put("quantity", Integer.toString(quantity));
        fields.put("expiresOn", expiresOn == null ? null : expiresOn.toString());
        return fields;
    }

    Long getId() {
        return id;
    }

    Long getItemId() {
        return itemId;
    }

    int getQuantity() {
        return quantity;
    }

    LocalDate getExpiresOn() {
        return expiresOn;
    }

    long getVersion() {
        return version;
    }
}
