package rs.elan.app.stock;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Version;
import java.util.LinkedHashMap;
import java.util.Map;

@Entity
class StockItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    private String unit;

    /** Reaching this quantity is the moment to order. */
    private int minimum;

    private boolean active = true;

    @Version
    private long version;

    protected StockItem() {
    }

    StockItem(String name, String unit, int minimum) {
        update(name, unit, minimum, true);
    }

    final void update(String name, String unit, int minimum, boolean active) {
        this.name = name;
        this.unit = unit;
        this.minimum = minimum;
        this.active = active;
    }

    Map<String, String> snapshot() {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("name", name);
        fields.put("unit", unit);
        fields.put("minimum", Integer.toString(minimum));
        fields.put("active", Boolean.toString(active));
        return fields;
    }

    Long getId() {
        return id;
    }

    String getName() {
        return name;
    }

    String getUnit() {
        return unit;
    }

    int getMinimum() {
        return minimum;
    }

    boolean isActive() {
        return active;
    }

    long getVersion() {
        return version;
    }
}
