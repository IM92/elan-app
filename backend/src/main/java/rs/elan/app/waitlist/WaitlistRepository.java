package rs.elan.app.waitlist;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface WaitlistRepository extends JpaRepository<WaitlistEntry, Long> {

    List<WaitlistEntry> findAllByStatusInOrderByCreatedAt(Collection<WaitlistEntry.Status> statuses);

    List<WaitlistEntry> findTop100ByStatusInOrderByCreatedAtDesc(Collection<WaitlistEntry.Status> statuses);

    boolean existsByPhoneAndInterestAndStatusIn(String phone, String interest,
            Collection<WaitlistEntry.Status> statuses);
}
