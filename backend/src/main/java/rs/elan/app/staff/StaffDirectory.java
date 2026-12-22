package rs.elan.app.staff;

import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rs.elan.app.common.ApiException;

/** What other features may ask about staff. */
@Service
@Transactional(readOnly = true)
public class StaffDirectory {

    private final StaffRepository repository;

    StaffDirectory(StaffRepository repository) {
        this.repository = repository;
    }

    public Staff get(long id) {
        return repository.findById(id).orElseThrow(ApiException::notFound);
    }

    public List<Staff> activeWithAnyRole(Collection<Role> roles) {
        return repository.findAllByOrderByLastNameAscFirstNameAsc().stream()
                .filter(staff -> staff.isActive() && staff.getRoles().stream().anyMatch(roles::contains))
                .toList();
    }
}
