package rs.elan.app.staff;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Entity
public class Staff {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String username;

    private String firstName;

    private String lastName;

    private String passwordHash;

    private int credentialsVersion;

    private boolean active = true;

    /** Written only by the login queries in StaffRepository. */
    @Column(insertable = false, updatable = false)
    private Instant lockedUntil;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "staff_role", joinColumns = @JoinColumn(name = "staff_id"))
    @Column(name = "role")
    @Enumerated(EnumType.STRING)
    private Set<Role> roles = EnumSet.noneOf(Role.class);

    @Version
    private long version;

    protected Staff() {
    }

    Staff(String username, String firstName, String lastName, Set<Role> roles, String passwordHash) {
        this.username = username;
        this.firstName = firstName;
        this.lastName = lastName;
        this.roles = EnumSet.copyOf(roles);
        this.passwordHash = passwordHash;
    }

    void update(String firstName, String lastName, Set<Role> roles, boolean active) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.roles.retainAll(roles);
        this.roles.addAll(roles);
        this.active = active;
    }

    void changePassword(String passwordHash) {
        this.passwordHash = passwordHash;
        this.credentialsVersion++;
    }

    boolean isLockedAt(Instant now) {
        return lockedUntil != null && lockedUntil.isAfter(now);
    }

    boolean isActiveAdmin() {
        return active && roles.contains(Role.ADMIN);
    }

    /** The audited fields as text. Never includes the password hash. */
    Map<String, String> snapshot() {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("username", username);
        fields.put("firstName", firstName);
        fields.put("lastName", lastName);
        fields.put("roles", roles.stream().sorted().map(Role::name).collect(Collectors.joining(", ")));
        fields.put("active", String.valueOf(active));
        return fields;
    }

    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public String getFullName() {
        return firstName + " " + lastName;
    }

    String getPasswordHash() {
        return passwordHash;
    }

    int getCredentialsVersion() {
        return credentialsVersion;
    }

    public boolean isActive() {
        return active;
    }

    public Set<Role> getRoles() {
        return roles;
    }

    public long getVersion() {
        return version;
    }
}
