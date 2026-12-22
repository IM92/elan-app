package rs.elan.app.staff;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class LoginService {

    private static final int MAX_FAILED_LOGINS = 5;
    private static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    private final StaffRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final String dummyHash;

    LoginService(StaffRepository repository, PasswordEncoder passwordEncoder, Clock clock) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode("unused");
    }

    /** Empty for every kind of failure, so that the answer does not reveal which usernames exist. */
    @Transactional
    Optional<Staff> login(String username, String password) {
        Instant now = clock.instant();
        Optional<Staff> found = repository.findByUsername(username.strip().toLowerCase(Locale.ROOT));
        // Always compare against some hash, so that unknown usernames take equally long.
        boolean matches = passwordEncoder.matches(password, found.map(Staff::getPasswordHash).orElse(dummyHash));
        if (found.isEmpty() || !found.get().isActive() || found.get().isLockedAt(now)) {
            return Optional.empty();
        }
        Staff staff = found.get();
        if (!matches) {
            repository.recordFailedLogin(staff.getId(), MAX_FAILED_LOGINS, now.plus(LOCK_DURATION));
            return Optional.empty();
        }
        repository.clearFailedLogins(staff.getId());
        return found;
    }
}
