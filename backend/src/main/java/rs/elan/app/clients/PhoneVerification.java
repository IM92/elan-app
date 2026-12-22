package rs.elan.app.clients;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;
import rs.elan.app.common.ApiException;
import rs.elan.app.common.RateLimiter;
import rs.elan.app.integrations.NotDeliveredException;
import rs.elan.app.integrations.SmsClient;

/**
 * Proves with a code sent by SMS that a phone number belongs to whoever typed it. Kept in memory, which is
 * enough for one server; after a restart a visitor asks for a new code.
 */
@Service
public class PhoneVerification {

    private static final Duration VALID_FOR = Duration.ofMinutes(10);
    private static final int MAX_WRONG_CODES = 5;
    private static final int MAX_PER_PHONE = 3;

    /** {@code trialCode} is null unless SMS is simulated, because then nobody receives the code. */
    public record Started(String id, String trialCode) {
    }

    private static final class Pending {

        private final String phone;
        private final String code;
        private final Instant expiresAt;
        private int wrongCodes;

        private Pending(String phone, String code, Instant expiresAt) {
            this.phone = phone;
            this.code = code;
            this.expiresAt = expiresAt;
        }
    }

    private final SmsClient sms;
    private final MessageSource texts;
    private final Clock clock;
    private final boolean simulated;
    private final RateLimiter perPhone;
    /** Every SMS costs money, so this limits what anybody can make the clinic pay. */
    private final RateLimiter perDay;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Pending> pending = new ConcurrentHashMap<>();

    PhoneVerification(SmsClient sms, MessageSource texts, Clock clock,
            @Value("${elan.channels.simulated}") boolean simulated,
            @Value("${elan.phone-verification.max-per-day}") int maxPerDay) {
        this.sms = sms;
        this.texts = texts;
        this.clock = clock;
        this.simulated = simulated;
        this.perPhone = new RateLimiter(MAX_PER_PHONE, Duration.ofHours(1), clock);
        this.perDay = new RateLimiter(maxPerDay, Duration.ofDays(1), clock);
    }

    /** Sends a code. The answer is the same whether or not the number belongs to a client. */
    public Started start(String phone, Language language) {
        perPhone.check(phone);
        if (!perDay.tryAcquire("all")) {
            perPhone.release(phone);
            throw ApiException.badGateway("error.code-not-sent");
        }
        String code = "%06d".formatted(random.nextInt(1_000_000));
        try {
            sms.send(phone, texts.getMessage("booking.code", new Object[] {code}, Locale.of(language.name())));
        } catch (NotDeliveredException e) {
            perPhone.release(phone);
            perDay.release("all");
            throw ApiException.badGateway("error.code-not-sent");
        }
        Instant now = clock.instant();
        pending.values().removeIf(each -> !each.expiresAt.isAfter(now));
        byte[] secret = new byte[24];
        random.nextBytes(secret);
        String id = Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
        pending.put(id, new Pending(phone, code, now.plus(VALID_FOR)));
        return new Started(id, simulated ? code : null);
    }

    /** The code stays valid, so that a visitor whose slot is gone can take another one with it. */
    public void require(String id, String phone, String code) {
        Pending found = pending.get(id);
        if (found == null || !found.phone.equals(phone)) {
            throw ApiException.conflict("error.code-expired");
        }
        synchronized (found) {
            if (found.wrongCodes >= MAX_WRONG_CODES || !found.expiresAt.isAfter(clock.instant())) {
                throw ApiException.conflict("error.code-expired");
            }
            if (!found.code.equals(code.strip())) {
                found.wrongCodes++;
                throw ApiException.invalidField("code", "validation.code");
            }
        }
    }

    /** One code books one appointment. */
    public void finish(String id) {
        pending.remove(id);
    }
}
