package rs.elan.app.staff;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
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
}
