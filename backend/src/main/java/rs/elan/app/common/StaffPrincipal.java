package rs.elan.app.common;

import java.io.Serializable;

/** The signed-in staff member as kept in the session. Roles are read from the database on each request. */
public record StaffPrincipal(long id, int credentialsVersion) implements Serializable {
}
