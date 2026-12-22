package rs.elan.app.tasks;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import rs.elan.app.staff.Role;
import rs.elan.app.staff.Staff;

@Entity
class Task {

    /** For one person, for everyone with a role, or for the whole team when both are null. */
    record Details(String title, String note, Staff assignedTo, Role assignedRole, LocalDate dueOn) {
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String title;

    private String note;

    @ManyToOne
    @JoinColumn(name = "assigned_to")
    private Staff assignedTo;

    @Enumerated(EnumType.STRING)
    private Role assignedRole;

    private LocalDate dueOn;

    /** Null when the app itself asked. */
    @ManyToOne
    @JoinColumn(name = "created_by")
    private Staff createdBy;

    private Instant createdAt;

    @ManyToOne
    @JoinColumn(name = "done_by")
    private Staff doneBy;

    private Instant doneAt;

    @Version
    private long version;

    protected Task() {
    }

    Task(Details details, Staff createdBy, Instant now) {
        update(details);
        this.createdBy = createdBy;
        createdAt = now;
    }

    final void update(Details details) {
        title = details.title();
        note = details.note();
        assignedTo = details.assignedTo();
        assignedRole = details.assignedRole();
        dueOn = details.dueOn();
    }

    void finish(Staff by, Instant now) {
        doneBy = by;
        doneAt = now;
    }

    void reopen() {
        doneBy = null;
        doneAt = null;
    }

    /** People see what is meant for them and what they asked of others; administrators see everything. */
    boolean isVisibleTo(Staff person) {
        boolean forEveryone = assignedTo == null && assignedRole == null;
        return forEveryone || isManagedBy(person)
                || assignedTo != null && assignedTo.getId().equals(person.getId())
                || assignedRole != null && person.getRoles().contains(assignedRole);
    }

    /** Changing and deleting is for whoever created the task, and for administrators. */
    boolean isManagedBy(Staff person) {
        return createdBy != null && createdBy.getId().equals(person.getId()) || person.getRoles().contains(Role.ADMIN);
    }

    Long getId() {
        return id;
    }

    String getTitle() {
        return title;
    }

    String getNote() {
        return note;
    }

    Staff getAssignedTo() {
        return assignedTo;
    }

    Role getAssignedRole() {
        return assignedRole;
    }

    LocalDate getDueOn() {
        return dueOn;
    }

    Staff getCreatedBy() {
        return createdBy;
    }

    Staff getDoneBy() {
        return doneBy;
    }

    Instant getDoneAt() {
        return doneAt;
    }

    long getVersion() {
        return version;
    }
}
