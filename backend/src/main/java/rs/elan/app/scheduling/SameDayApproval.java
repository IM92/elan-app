package rs.elan.app.scheduling;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/** A doctor's permission for one more treatment on a day on which the client already has an appointment. */
@Entity
class SameDayApproval {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long clientId;

    private Long treatmentId;

    private LocalDate day;

    private Long approvedBy;

    private Instant approvedAt;

    protected SameDayApproval() {
    }

    SameDayApproval(Long clientId, Long treatmentId, LocalDate day, Long approvedBy, Instant approvedAt) {
        this.clientId = clientId;
        this.treatmentId = treatmentId;
        this.day = day;
        this.approvedBy = approvedBy;
        this.approvedAt = approvedAt;
    }

    Map<String, String> snapshot() {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("clientId", clientId.toString());
        fields.put("treatmentId", treatmentId.toString());
        fields.put("day", day.toString());
        return fields;
    }

    Long getId() {
        return id;
    }

    Long getClientId() {
        return clientId;
    }

    Long getTreatmentId() {
        return treatmentId;
    }

    LocalDate getDay() {
        return day;
    }

    Long getApprovedBy() {
        return approvedBy;
    }

    Instant getApprovedAt() {
        return approvedAt;
    }
}
