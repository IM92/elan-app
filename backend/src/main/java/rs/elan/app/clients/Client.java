package rs.elan.app.clients;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Entity
public class Client {

    /** The fields a person can edit, already cleaned up. */
    record Details(String firstName, String lastName, String phone, String instagram, String email,
            Language preferredLanguage, boolean reminderConsent, boolean marketingConsent) {
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String firstName;

    private String lastName;

    private String phone;

    private String instagram;

    private String email;

    @Enumerated(EnumType.STRING)
    private Language preferredLanguage;

    private Instant reminderConsentAt;

    private Instant marketingConsentAt;

    @Version
    private long version;

    protected Client() {
    }

    Client(Details details, Instant now) {
        update(details, now);
    }

    final void update(Details details, Instant now) {
        firstName = details.firstName();
        lastName = details.lastName();
        phone = details.phone();
        instagram = details.instagram();
        email = details.email();
        preferredLanguage = details.preferredLanguage();
        reminderConsentAt = consentTime(reminderConsentAt, details.reminderConsent(), now);
        marketingConsentAt = consentTime(marketingConsentAt, details.marketingConsent(), now);
    }

    /** Keeps the original time of a consent that is still given. */
    private static Instant consentTime(Instant current, boolean given, Instant now) {
        if (!given) {
            return null;
        }
        return current != null ? current : now;
    }

    Map<String, String> snapshot() {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("firstName", firstName);
        fields.put("lastName", lastName);
        fields.put("phone", phone);
        fields.put("instagram", instagram);
        fields.put("email", email);
        fields.put("preferredLanguage", preferredLanguage.name());
        fields.put("reminderConsentAt", reminderConsentAt == null ? null : reminderConsentAt.toString());
        fields.put("marketingConsentAt", marketingConsentAt == null ? null : marketingConsentAt.toString());
        return fields;
    }

    public Long getId() {
        return id;
    }

    public String getFullName() {
        return firstName + " " + lastName;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public String getPhone() {
        return phone;
    }

    public String getInstagram() {
        return instagram;
    }

    public String getEmail() {
        return email;
    }

    public Language getPreferredLanguage() {
        return preferredLanguage;
    }

    public Instant getReminderConsentAt() {
        return reminderConsentAt;
    }

    public Instant getMarketingConsentAt() {
        return marketingConsentAt;
    }

    public long getVersion() {
        return version;
    }
}
