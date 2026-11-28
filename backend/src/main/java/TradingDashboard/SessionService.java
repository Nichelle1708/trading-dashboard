package TradingDashboard;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Issues and resolves the cookies that tie a browser to an account:
 * TD_SESSION for a signed-in account, and TD_PENDING for a Zerodha login that is in progress.
 * Only SHA-256 hashes of cookie values are stored in the database.
 */
@Service
public class SessionService {

    public static final String SESSION_COOKIE = "TD_SESSION";
    public static final String PENDING_COOKIE = "TD_PENDING";
    private static final Duration PENDING_TTL = Duration.ofMinutes(10);

    private final SecureRandom random = new SecureRandom();
    private final UserSessionRepository sessions;
    private final PendingLoginRepository pendingLogins;
    private final Duration ttl;
    private final boolean secureCookie;

    public SessionService(UserSessionRepository sessions,
                          PendingLoginRepository pendingLogins,
                          @Value("${app.session.ttl-hours:720}") long ttlHours,
                          @Value("${app.session.secure-cookie:false}") boolean secureCookie) {
        this.sessions = sessions;
        this.pendingLogins = pendingLogins;
        this.ttl = Duration.ofHours(ttlHours);
        this.secureCookie = secureCookie;
    }

    // ---- logged-in sessions ----

    public void startSession(AppUser user, HttpServletResponse response) {
        String token = newToken();
        sessions.save(new UserSession(hash(token), user, Instant.now().plus(ttl)));
        setCookie(response, SESSION_COOKIE, token, ttl);
    }

    public Optional<AppUser> currentUser(HttpServletRequest request) {
        return readCookie(request, SESSION_COOKIE)
                .flatMap(token -> sessions.findById(hash(token)))
                .filter(s -> s.getExpiresAt().isAfter(Instant.now()))
                .map(UserSession::getUser);
    }

    public void endSession(HttpServletRequest request, HttpServletResponse response) {
        readCookie(request, SESSION_COOKIE).ifPresent(token -> sessions.deleteById(hash(token)));
        setCookie(response, SESSION_COOKIE, "", Duration.ZERO);
    }

    // ---- logins in progress ----

    /** Remembers which account this browser is connecting to Zerodha, until Zerodha redirects back. */
    public void startPendingLogin(AppUser account, HttpServletResponse response) {
        String token = newToken();
        pendingLogins.save(new PendingLogin(hash(token), account, Instant.now().plus(PENDING_TTL)));
        setCookie(response, PENDING_COOKIE, token, PENDING_TTL);
    }

    /** Returns and removes this browser's pending login. Each one can be used only once. */
    public Optional<PendingLogin> takePendingLogin(HttpServletRequest request, HttpServletResponse response) {
        setCookie(response, PENDING_COOKIE, "", Duration.ZERO);
        return readCookie(request, PENDING_COOKIE).map(SessionService::hash).flatMap(id -> {
            Optional<PendingLogin> pending = pendingLogins.findById(id);
            pending.ifPresent(p -> pendingLogins.deleteById(id));
            return pending.filter(p -> p.getExpiresAt().isAfter(Instant.now()));
        });
    }

    @Scheduled(fixedRate = 60 * 60 * 1000)
    public void purgeExpired() {
        sessions.deleteExpired(Instant.now());
        pendingLogins.deleteExpired(Instant.now());
    }

    // ---- helpers ----

    private String newToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private void setCookie(HttpServletResponse response, String name, String value, Duration maxAge) {
        // SameSite=Lax still sends the cookie when Zerodha redirects the browser back to us.
        ResponseCookie cookie = ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Lax")
                .path("/")
                .maxAge(maxAge)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private Optional<String> readCookie(HttpServletRequest request, String name) {
        if (request.getCookies() == null) {
            return Optional.empty();
        }
        for (var c : request.getCookies()) {
            if (name.equals(c.getName()) && c.getValue() != null && !c.getValue().isBlank()) {
                return Optional.of(c.getValue());
            }
        }
        return Optional.empty();
    }

    private static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
