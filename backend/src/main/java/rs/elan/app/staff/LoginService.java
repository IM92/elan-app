package rs.elan.app.staff;

import java.time.Clock;
import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rs.elan.app.common.RateLimiter;

/**
 * Wrong passwords block the address they come from, never the account itself: otherwise anybody who knows a
 * username could keep that person out of the app.
 */
@Service
class LoginService {

    private static final int MAX_FAILED_PER_ACCOUNT = 5;
    /** Higher, because everybody in the clinic shares one address. */
    private static final int MAX_FAILED_PER_ADDRESS = 30;
    private static final Duration PERIOD = Duration.ofMinutes(15);

    private final StaffRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final String dummyHash;
    private final RateLimiter perAccount;
    private final RateLimiter perAddress;

    LoginService(StaffRepository repository, PasswordEncoder passwordEncoder, Clock clock) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.dummyHash = passwordEncoder.encode("unused");
        this.perAccount = new RateLimiter(MAX_FAILED_PER_ACCOUNT, PERIOD, clock);
        this.perAddress = new RateLimiter(MAX_FAILED_PER_ADDRESS, PERIOD, clock);
    }

    /** Empty for every kind of failure, so that the answer does not reveal which usernames exist. */
    @Transactional(readOnly = true)
    Optional<Staff> login(String username, String password, String address) {
        String name = username.strip().toLowerCase(Locale.ROOT);
        Optional<Staff> found = repository.findByUsername(name);
        // With the version, so that a new password also starts a new count.
        String account = address + " " + name + " " + found.map(Staff::getCredentialsVersion).orElse(0);
        // Counted before the password is checked, so that parallel attempts cannot slip through.
        if (!perAddress.tryAcquire(address) || !perAccount.tryAcquire(account)) {
            return Optional.empty();
        }
        // Always compare against some hash, so that unknown usernames take equally long.
        boolean matches = passwordEncoder.matches(password, found.map(Staff::getPasswordHash).orElse(dummyHash));
        if (!matches || found.isEmpty() || !found.get().isActive()) {
            return Optional.empty();
        }
        perAddress.release(address);
        perAccount.reset(account);
        return found;
    }
}
