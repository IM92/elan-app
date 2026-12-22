package rs.elan.app.scheduling;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Version;
import java.time.Duration;
import java.util.EnumSet;
import java.util.Set;
import rs.elan.app.staff.Role;

@Entity
public class Treatment {

    /** The name in other languages, for the website. Null where there is none yet. */
    @Embeddable
    record Translations(String nameEn, String nameRu, String nameUk) {

        static final Translations NONE = new Translations(null, null, null);
    }

    record Details(String name, Translations translations, int durationMin, int bufferMin, int staffBufferMin, Set<Role> performedBy,
            String roomType, String deviceType, boolean consultation, boolean requiresPriorConsultation) {
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    /** Null when there is none at all. */
    @Embedded
    private Translations translations;

    private int durationMin;

    private int bufferMin;

    private int staffBufferMin;

    /** Anyone with at least one of these roles can perform the treatment. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "treatment_role", joinColumns = @JoinColumn(name = "treatment_id"))
    @Column(name = "role")
    @Enumerated(EnumType.STRING)
    private Set<Role> performedBy = EnumSet.noneOf(Role.class);

    private String roomType;

    private String deviceType;

    /** Marks the visits that count as the prior consultation other treatments may require. */
    private boolean consultation;

    private boolean requiresPriorConsultation;

    private boolean active;

    @Version
    private long version;

    protected Treatment() {
    }

    Treatment(Details details) {
        update(details, true);
    }

    final void update(Details details, boolean active) {
        name = details.name();
        translations = details.translations();
        durationMin = details.durationMin();
        bufferMin = details.bufferMin();
        staffBufferMin = details.staffBufferMin();
        performedBy.retainAll(details.performedBy());
        performedBy.addAll(details.performedBy());
        roomType = details.roomType();
        deviceType = details.deviceType();
        consultation = details.consultation();
        requiresPriorConsultation = details.requiresPriorConsultation();
        this.active = active;
    }

    Duration duration() {
        return Duration.ofMinutes(durationMin);
    }

    /** Cleaning time that blocks the room and the device. */
    Duration buffer() {
        return Duration.ofMinutes(bufferMin);
    }

    Duration staffBuffer() {
        return Duration.ofMinutes(staffBufferMin);
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    Translations getTranslations() {
        return translations == null ? Translations.NONE : translations;
    }

    void setTranslations(Translations translations) {
        this.translations = translations;
    }

    public int getDurationMin() {
        return durationMin;
    }

    public int getBufferMin() {
        return bufferMin;
    }

    public int getStaffBufferMin() {
        return staffBufferMin;
    }

    public Set<Role> getPerformedBy() {
        return performedBy;
    }

    public String getRoomType() {
        return roomType;
    }

    public String getDeviceType() {
        return deviceType;
    }

    public boolean isConsultation() {
        return consultation;
    }

    public boolean isRequiresPriorConsultation() {
        return requiresPriorConsultation;
    }

    public boolean isActive() {
        return active;
    }

    public long getVersion() {
        return version;
    }
}
