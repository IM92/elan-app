package rs.elan.app.waitlist;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import rs.elan.app.clients.Language;
import rs.elan.app.scheduling.Treatment;

/** Somebody who wants an appointment that was not free when they asked. */
@Entity
class WaitlistEntry {

    enum Status { NEW, CONTACTED, BOOKED, CLOSED }

    enum Source { WEB, RECEPTION }

    /** Who is waiting and for what, already cleaned up. */
    record Details(String firstName, String lastName, String phone, String email, Language preferredLanguage,
            String interest) {
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String firstName;

    private String lastName;

    private String phone;

    private String email;

    @Enumerated(EnumType.STRING)
    private Language preferredLanguage;

    private String interest;

    @ManyToOne
    private Treatment treatment;

    private Instant contactConsentAt;

    @Enumerated(EnumType.STRING)
    private Source source;

    @Enumerated(EnumType.STRING)
    private Status status;

    private String note;

    private Long clientId;

    private Instant createdAt;

    @Version
    private long version;

    protected WaitlistEntry() {
    }

    WaitlistEntry(Details details, Treatment treatment, String note, Source source, Instant now) {
        firstName = details.firstName();
        lastName = details.lastName();
        phone = details.phone();
        email = details.email();
        preferredLanguage = details.preferredLanguage();
        interest = details.interest();
        this.treatment = treatment;
        this.note = note;
        this.source = source;
        status = Status.NEW;
        contactConsentAt = now;
        createdAt = now;
    }

    void update(Status status, Treatment treatment, String note) {
        this.status = status;
        this.treatment = treatment;
        this.note = note;
    }

    void changeStatus(Status status) {
        this.status = status;
    }

    void becomeClient(long clientId) {
        this.clientId = clientId;
    }

    boolean isOpen() {
        return status == Status.NEW || status == Status.CONTACTED;
    }

    Map<String, String> snapshot() {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("firstName", firstName);
        fields.put("lastName", lastName);
        fields.put("phone", phone);
        fields.put("email", email);
        fields.put("preferredLanguage", preferredLanguage.name());
        fields.put("interest", interest);
        fields.put("treatmentId", treatment == null ? null : treatment.getId().toString());
        fields.put("contactConsentAt", contactConsentAt.toString());
        fields.put("status", status.name());
        fields.put("note", note);
        fields.put("clientId", clientId == null ? null : clientId.toString());
        return fields;
    }

    Long getId() {
        return id;
    }

    String getFirstName() {
        return firstName;
    }

    String getLastName() {
        return lastName;
    }

    String getPhone() {
        return phone;
    }

    String getEmail() {
        return email;
    }

    Language getPreferredLanguage() {
        return preferredLanguage;
    }

    String getInterest() {
        return interest;
    }

    Treatment getTreatment() {
        return treatment;
    }

    Source getSource() {
        return source;
    }

    Status getStatus() {
        return status;
    }

    String getNote() {
        return note;
    }

    Long getClientId() {
        return clientId;
    }

    Instant getCreatedAt() {
        return createdAt;
    }

    long getVersion() {
        return version;
    }
}
