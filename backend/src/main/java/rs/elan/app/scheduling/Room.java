package rs.elan.app.scheduling;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Version;

@Entity
public class Room {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    private String roomType;

    private boolean active = true;

    @Version
    private long version;

    protected Room() {
    }

    Room(String name, String roomType) {
        this.name = name;
        this.roomType = roomType;
    }

    void update(String name, String roomType, boolean active) {
        this.name = name;
        this.roomType = roomType;
        this.active = active;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getRoomType() {
        return roomType;
    }

    public boolean isActive() {
        return active;
    }

    public long getVersion() {
        return version;
    }
}
