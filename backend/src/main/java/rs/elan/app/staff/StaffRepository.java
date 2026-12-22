package rs.elan.app.staff;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.NativeQuery;

interface StaffRepository extends JpaRepository<Staff, Long> {

    Optional<Staff> findByUsername(String username);

    List<Staff> findAllByOrderByLastNameAscFirstNameAsc();

    /** Serialises changes that could remove the last administrator, until the transaction ends. */
    @NativeQuery("SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtext('staff_admins'))) AS locked")
    int lockAdminChanges();

    @NativeQuery("""
            SELECT count(*) FROM staff s JOIN staff_role r ON r.staff_id = s.id
            WHERE s.active AND r.role = 'ADMIN' AND s.id <> :staffId""")
    long countOtherActiveAdmins(long staffId);

    /*
     * Login counters are updated directly, so that parallel attempts are all counted and
     * a login never makes someone else's open edit form stale.
     */

    @Modifying
    @NativeQuery("""
            UPDATE staff SET
                failed_logins = CASE WHEN failed_logins + 1 >= :limit THEN 0 ELSE failed_logins + 1 END,
                locked_until = CASE WHEN failed_logins + 1 >= :limit THEN CAST(:lockUntil AS timestamptz) END
            WHERE id = :staffId""")
    void recordFailedLogin(long staffId, int limit, Instant lockUntil);

    @Modifying
    @NativeQuery("UPDATE staff SET failed_logins = 0, locked_until = NULL WHERE id = :staffId")
    void clearFailedLogins(long staffId);
}
