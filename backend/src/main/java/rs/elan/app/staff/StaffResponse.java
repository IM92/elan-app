package rs.elan.app.staff;

import java.util.List;

record StaffResponse(long id, String username, String firstName, String lastName, List<Role> roles, boolean active,
        long version) {

    static StaffResponse of(Staff staff) {
        return new StaffResponse(staff.getId(), staff.getUsername(), staff.getFirstName(), staff.getLastName(),
                staff.getRoles().stream().sorted().toList(), staff.isActive(), staff.getVersion());
    }
}
