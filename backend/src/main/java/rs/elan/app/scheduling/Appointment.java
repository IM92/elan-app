package rs.elan.app.scheduling;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import rs.elan.app.clients.Client;
import rs.elan.app.staff.Staff;

@Entity
public class Appointment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    private Client client;

    @ManyToOne(fetch = FetchType.LAZY)
    private Treatment treatment;

    @ManyToOne(fetch = FetchType.LAZY)
    private Staff staff;

    @ManyToOne(fetch = FetchType.LAZY)
    private Room room;

    @ManyToOne(fetch = FetchType.LAZY)
    private Device device;

    private Instant startsAt;

    private Instant endsAt;

    /** Room and device are free again from here on. */
    private Instant blockedUntil;

    /** The staff member is free again from here on. */
    private Instant staffBlockedUntil;

    @Enumerated(EnumType.STRING)
    private AppointmentStatus status;

    private Instant expiresAt;

    @Enumerated(EnumType.STRING)
    private AppointmentSource source;

    @JoinColumn(name = "created_by")
    @ManyToOne(fetch = FetchType.LAZY)
    private Staff createdBy;

    /** The client booked, moved or cancelled without us, and nobody at the reception has noticed it yet. */
    private boolean unseen;

    /** What the client did last without us; null when it was never anything. */
    @Enumerated(EnumType.STRING)
    private ClientAction clientAction;

    /** The clinic cancelled or moved it, and nobody has told the client yet. */
    private boolean informClient;

    @Version
    private long version;

    protected Appointment() {
    }

    static Appointment held(Client client, Treatment treatment, Slot slot, AppointmentSource source, Staff createdBy,
            Instant expiresAt) {
        Appointment appointment = new Appointment();
        appointment.client = client;
        appointment.treatment = treatment;
        appointment.source = source;
        appointment.createdBy = createdBy;
        appointment.unseen = createdBy == null;
        appointment.clientAction = createdBy == null ? ClientAction.BOOKED : null;
        appointment.status = AppointmentStatus.HELD;
        appointment.expiresAt = expiresAt;
        appointment.moveTo(slot);
        return appointment;
    }

    void moveTo(Slot slot) {
        staff = slot.staff();
        room = slot.room();
        device = slot.device();
        startsAt = slot.startsAt();
        endsAt = startsAt.plus(treatment.duration());
        blockedUntil = endsAt.plus(treatment.buffer());
        staffBlockedUntil = endsAt.plus(treatment.staffBuffer());
    }

    void changeStatus(AppointmentStatus status) {
        this.status = status;
        this.expiresAt = null;
    }

    void markSeen() {
        unseen = false;
    }

    /** The client moved or cancelled a confirmed appointment, so the reception has to hear about it. */
    void changedByClient(ClientAction action) {
        clientAction = action;
        unseen = true;
        informClient = false;
    }

    /** The clinic moved or cancelled a confirmed appointment. */
    void changedByClinic(boolean clientInformed) {
        informClient = !clientInformed;
    }

    void markInformed() {
        informClient = false;
    }

    /** Replaces the planned end with the real one. */
    void finishedAt(Instant endsAt, Instant blockedUntil, Instant staffBlockedUntil) {
        this.endsAt = endsAt;
        this.blockedUntil = blockedUntil;
        this.staffBlockedUntil = staffBlockedUntil;
    }

    boolean isExpiredHoldAt(Instant now) {
        return status == AppointmentStatus.HELD && !expiresAt.isAfter(now);
    }

    Map<String, String> snapshot() {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("clientId", client.getId().toString());
        fields.put("treatmentId", treatment.getId().toString());
        fields.put("staffId", staff.getId().toString());
        fields.put("roomId", room.getId().toString());
        fields.put("deviceId", device == null ? null : device.getId().toString());
        fields.put("startsAt", startsAt.toString());
        fields.put("endsAt", endsAt.toString());
        fields.put("status", status.name());
        fields.put("unseen", String.valueOf(unseen));
        fields.put("clientAction", clientAction == null ? null : clientAction.name());
        fields.put("informClient", String.valueOf(informClient));
        return fields;
    }

    public Long getId() {
        return id;
    }

    public Client getClient() {
        return client;
    }

    public Treatment getTreatment() {
        return treatment;
    }

    public Staff getStaff() {
        return staff;
    }

    public Room getRoom() {
        return room;
    }

    public Device getDevice() {
        return device;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public Instant getBlockedUntil() {
        return blockedUntil;
    }

    public Instant getStaffBlockedUntil() {
        return staffBlockedUntil;
    }

    public AppointmentStatus getStatus() {
        return status;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public AppointmentSource getSource() {
        return source;
    }

    public boolean isUnseen() {
        return unseen;
    }

    ClientAction getClientAction() {
        return clientAction;
    }

    public boolean isInformClient() {
        return informClient;
    }

    public long getVersion() {
        return version;
    }
}
