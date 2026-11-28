package TradingDashboard;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Slows down password guessing: after 5 wrong passwords for a username, sign-in for that
 * username is blocked for 15 minutes. Kept in memory, so it resets when the server restarts.
 */
@Component
public class LoginAttemptLimiter {

    private static final int MAX_FAILURES = 5;
    private static final Duration LOCKOUT = Duration.ofMinutes(15);

    private record Failures(int count, Instant lockedUntil) {
    }

    private final Map<String, Failures> failures = new ConcurrentHashMap<>();

    public boolean isLocked(String username) {
        Failures f = failures.get(username);
        return f != null && f.lockedUntil() != null && f.lockedUntil().isAfter(Instant.now());
    }

    public void recordFailure(String username) {
        failures.compute(username, (u, f) -> {
            int count = (f == null || (f.lockedUntil() != null && f.lockedUntil().isBefore(Instant.now())))
                    ? 1 : f.count() + 1;
            return new Failures(count, count >= MAX_FAILURES ? Instant.now().plus(LOCKOUT) : null);
        });
    }

    public void recordSuccess(String username) {
        failures.remove(username);
    }
}
