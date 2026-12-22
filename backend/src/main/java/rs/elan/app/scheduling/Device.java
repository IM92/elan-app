package rs.elan.app.scheduling;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Version;

@Entity
public class Device {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    private String deviceType;

    /** The only room this device is used in; null when it can be moved between rooms. */
    private Long homeRoomId;

    private boolean active = true;

    @Version
    private long version;

    protected Device() {
    }

    Device(String name, String deviceType, Long homeRoomId) {
        this.name = name;
        this.deviceType = deviceType;
        this.homeRoomId = homeRoomId;
    }

    void update(String name, String deviceType, Long homeRoomId, boolean active) {
        this.name = name;
        this.deviceType = deviceType;
        this.homeRoomId = homeRoomId;
        this.active = active;
    }

    boolean canBeUsedIn(Room room) {
        return homeRoomId == null || homeRoomId.equals(room.getId());
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDeviceType() {
        return deviceType;
    }

    public Long getHomeRoomId() {
        return homeRoomId;
    }

    public boolean isActive() {
        return active;
    }

    public long getVersion() {
        return version;
    }
}
