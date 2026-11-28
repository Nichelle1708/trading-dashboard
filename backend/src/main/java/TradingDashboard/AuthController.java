package TradingDashboard;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Dashboard accounts: register, sign in, sign out, and changing the stored Kite app keys.
 * The username is the person's Zerodha user ID; it is confirmed on their first Zerodha login.
 */
@RestController
public class AuthController {

    /** Zerodha user IDs: 2–4 letters then digits, e.g. AB1234 or KOG803. Stored uppercase. */
    private static final Pattern ZERODHA_ID = Pattern.compile("^[A-Z]{2,4}[0-9]{3,6}$");
    /** How long an unverified registration holds its Zerodha ID before someone else may claim it. */
    private static final Duration UNVERIFIED_HOLD = Duration.ofMinutes(15);
    private static final Pattern KITE_CREDENTIAL = Pattern.compile("^[A-Za-z0-9]{6,64}$");
    private static final int MIN_PASSWORD = 8;
    private static final int MAX_PASSWORD = 72; // BCrypt ignores anything longer

    private final AppUserRepository accounts;
    private final SessionService sessionService;
    private final CryptoService crypto;
    private final LoginAttemptLimiter limiter;
    private final AccountService accountService;
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder();
    /** Compared against when the username doesn't exist, so both cases take the same time. */
    private final String dummyHash = passwords.encode("timing-equaliser");

    public AuthController(AppUserRepository accounts, SessionService sessionService,
                          CryptoService crypto, LoginAttemptLimiter limiter, AccountService accountService) {
        this.accounts = accounts;
        this.sessionService = sessionService;
        this.crypto = crypto;
        this.limiter = limiter;
        this.accountService = accountService;
    }

    public record RegisterRequest(String username, String password, String apiKey, String apiSecret) {
    }

    public record SignInRequest(String username, String password) {
    }

    public record KiteKeysRequest(String apiKey, String apiSecret) {
    }

    @PostMapping("/api/auth/register")
    public Map<String, Object> register(@RequestBody RegisterRequest body, HttpServletResponse response) {
        String username = normaliseUsername(body.username());
        if (!ZERODHA_ID.matcher(username).matches()) {
            throw badRequest("Enter your Zerodha user ID, e.g. AB1234.");
        }
        String password = body.password() == null ? "" : body.password();
        if (password.length() < MIN_PASSWORD || password.length() > MAX_PASSWORD) {
            throw badRequest("Password must be 8–72 characters.");
        }
        String apiKey = requireKiteCredential(body.apiKey(), "API key");
        String apiSecret = requireKiteCredential(body.apiSecret(), "API secret");

        // A Zerodha ID belongs to whoever proves it by logging in to Zerodha. An account that never
        // did (e.g. someone typed another person's ID) only holds the ID for a short while.
        Optional<AppUser> existing = accounts.findByUsername(username);
        if (existing.isPresent()) {
            AppUser old = existing.get();
            if (old.getKiteUserId() != null) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "An account for this Zerodha ID already exists. Sign in instead.");
            }
            if (old.getCreatedAt().plus(UNVERIFIED_HOLD).isAfter(Instant.now())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "A registration for this Zerodha ID was just started. Try again in 15 minutes.");
            }
            accountService.delete(old);
        }

        AppUser account;
        try {
            account = accounts.save(new AppUser(username, passwords.encode(password), apiKey, crypto.encrypt(apiSecret)));
        } catch (DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account for this Zerodha ID already exists. Sign in instead.");
        }

        sessionService.startSession(account, response);
        return describe(account);
    }

    @PostMapping("/api/auth/login")
    public Map<String, Object> signIn(@RequestBody SignInRequest body, HttpServletResponse response) {
        String username = normaliseUsername(body.username());
        String password = body.password() == null ? "" : body.password();

        if (limiter.isLocked(username)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Too many wrong passwords. Try again in 15 minutes.");
        }

        AppUser account = accounts.findByUsername(username).orElse(null);
        boolean ok = passwords.matches(password, account != null ? account.getPasswordHash() : dummyHash)
                && account != null;
        if (!ok) {
            limiter.recordFailure(username);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong Zerodha user ID or password.");
        }

        limiter.recordSuccess(username);
        account.setLastLoginAt(Instant.now());
        accounts.save(account);
        sessionService.startSession(account, response);
        return describe(account);
    }

    @PostMapping("/api/auth/logout")
    public Map<String, Object> logout(HttpServletRequest request, HttpServletResponse response) {
        sessionService.endSession(request, response);
        return Map.of("loggedOut", true);
    }

    /** Who is signed in on this browser. 401 if nobody. */
    @GetMapping("/api/me")
    public Map<String, Object> me(HttpServletRequest request) {
        return describe(requireAccount(request));
    }

    /** Replace the stored Kite app key and secret (e.g. typo at registration, or a new Kite app). */
    @PutMapping("/api/account/kite-keys")
    public Map<String, Object> updateKiteKeys(@RequestBody KiteKeysRequest body, HttpServletRequest request) {
        AppUser account = requireAccount(request);
        account.setKiteApp(requireKiteCredential(body.apiKey(), "API key"),
                crypto.encrypt(requireKiteCredential(body.apiSecret(), "API secret")));
        accounts.save(account);
        return describe(account);
    }

    private AppUser requireAccount(HttpServletRequest request) {
        return sessionService.currentUser(request)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not signed in"));
    }

    private static Map<String, Object> describe(AppUser account) {
        Map<String, Object> me = new LinkedHashMap<>();
        me.put("username", account.getUsername());
        // Verified = the user has logged in to Zerodha as this ID at least once.
        me.put("verified", account.getKiteUserId() != null);
        me.put("kiteUserName", account.getKiteUserName());
        me.put("apiKey", account.getApiKey());
        me.put("kiteConnected", account.getAccessTokenEnc() != null);
        return me;
    }

    private static String normaliseUsername(String username) {
        return username == null ? "" : username.trim().toUpperCase(Locale.ROOT);
    }

    private static String requireKiteCredential(String value, String label) {
        String v = value == null ? "" : value.trim();
        if (!KITE_CREDENTIAL.matcher(v).matches()) {
            throw badRequest("Enter a valid Kite " + label + ".");
        }
        return v;
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
