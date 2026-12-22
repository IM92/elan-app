package rs.elan.app.audit;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** The old and new value of one field, as text. */
public record Change(
        @Schema(types = {"string", "null"}) String from,
        @Schema(types = {"string", "null"}) String to) {

    /** Compares two snapshots of a record and keeps only the fields that differ. */
    public static Map<String, Change> between(Map<String, String> before, Map<String, String> after) {
        Map<String, Change> changes = new LinkedHashMap<>();
        after.forEach((field, to) -> {
            String from = before.get(field);
            if (!Objects.equals(from, to)) {
                changes.put(field, new Change(from, to));
            }
        });
        return changes;
    }
}
