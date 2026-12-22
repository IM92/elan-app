package rs.elan.app.staff;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rs.elan.app.audit.AuditLog.Action;
import rs.elan.app.audit.AuditLog.EntityType;
import rs.elan.app.audit.AuditService;
import rs.elan.app.audit.Change;
import rs.elan.app.common.ApiException;

@Service
class StaffService {

    private static final int MIN_PASSWORD_CHARS = 12;
    /** BCrypt cannot use more than this. */
    private static final int MAX_PASSWORD_BYTES = 72;

    private final StaffRepository repository;
    private final AuditService audit;
    private final PasswordEncoder passwordEncoder;

    StaffService(StaffRepository repository, AuditService audit, PasswordEncoder passwordEncoder) {
        this.repository = repository;
        this.audit = audit;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    List<StaffResponse> list() {
        return repository.findAllByOrderByLastNameAscFirstNameAsc().stream().map(StaffResponse::of).toList();
    }

    @Transactional
    StaffResponse create(String username, String firstName, String lastName, Set<Role> roles, String password) {
        Staff staff = repository.saveAndFlush(
                new Staff(username, firstName.strip(), lastName.strip(), roles, encode("password", password)));
        audit.record(Action.CREATED, EntityType.STAFF, staff.getId(), Change.between(Map.of(), staff.snapshot()));
        return StaffResponse.of(staff);
    }

    @Transactional
    StaffResponse update(long id, String firstName, String lastName, Set<Role> roles, boolean active, long version) {
        repository.lockAdminChanges();
        Staff staff = find(id);
        if (staff.getVersion() != version) {
            throw new ObjectOptimisticLockingFailureException(Staff.class, id);
        }
        boolean wasActiveAdmin = staff.isActiveAdmin();
        Map<String, String> before = staff.snapshot();
        staff.update(firstName.strip(), lastName.strip(), roles, active);
        if (wasActiveAdmin && !staff.isActiveAdmin() && repository.countOtherActiveAdmins(id) == 0) {
            throw ApiException.conflict("error.last-admin");
        }
        Map<String, Change> changes = Change.between(before, staff.snapshot());
        if (!changes.isEmpty()) {
            audit.record(Action.UPDATED, EntityType.STAFF, id, changes);
        }
        repository.flush();
        return StaffResponse.of(staff);
    }

    @Transactional
    void resetPassword(long id, String password) {
        changePassword(find(id), "password", password);
        repository.clearFailedLogins(id);
    }

    /** Returns the updated record, so that the caller can keep the current session signed in. */
    @Transactional
    Staff changeOwnPassword(long id, String currentPassword, String newPassword) {
        Staff staff = find(id);
        if (!passwordEncoder.matches(currentPassword, staff.getPasswordHash())) {
            throw ApiException.invalidField("currentPassword", "validation.current-password");
        }
        changePassword(staff, "newPassword", newPassword);
        return staff;
    }

    private void changePassword(Staff staff, String field, String password) {
        staff.changePassword(encode(field, password));
        repository.flush();
        audit.record(Action.PASSWORD_CHANGED, EntityType.STAFF, staff.getId(), Map.of());
    }

    private String encode(String field, String password) {
        if (password.length() < MIN_PASSWORD_CHARS
                || password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw ApiException.invalidField(field, "validation.password");
        }
        return passwordEncoder.encode(password);
    }

    private Staff find(long id) {
        return repository.findById(id).orElseThrow(ApiException::notFound);
    }
}
