package TradingDashboard;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.view.RedirectView;

/**
 * Zerodha login and holdings. Every account brings its own Kite Connect app (API key + secret,
 * stored at registration), so a free "Personal" Kite app works: each person logs in through the
 * app they own. Zerodha still asks for their Zerodha login and 2FA once a day.
 */
@RestController
public class KiteController {

    private static final Logger log = LoggerFactory.getLogger(KiteController.class);

    private final AppUserRepository users;
    private final SessionService sessionService;
    private final CryptoService crypto;
    private final AccountService accountService;
    private final RestClient kite = RestClient.builder()
            .baseUrl("https://api.kite.trade")
            .defaultHeader("X-Kite-Version", "3")
            .build();

    @Value("${app.frontend-url}")
    private String frontendUrl;
    @Value("${app.backend-url}")
    private String backendUrl;

    public KiteController(AppUserRepository users, SessionService sessionService, CryptoService crypto,
                          AccountService accountService) {
        this.users = users;
        this.sessionService = sessionService;
        this.crypto = crypto;
        this.accountService = accountService;
    }

    /** What the setup screen needs to show: the Redirect URL users must put in their Kite app. */
    @GetMapping("/api/config")
    public Map<String, String> config() {
        return Map.of("callbackUrl", backendUrl + "/api/kite/callback");
    }

    /**
     * Starts a Zerodha login for the signed-in account, using the API key stored at registration.
     * Returns the Zerodha login URL for the browser to go to.
     */
    @PostMapping("/api/kite/connect")
    public Map<String, String> connect(HttpServletRequest request, HttpServletResponse response) {
        AppUser account = requireUser(request);
        sessionService.startPendingLogin(account, response);
        return Map.of("loginUrl", "https://kite.zerodha.com/connect/login?v=3&api_key=" + account.getApiKey());
    }

    /**
     * Zerodha redirects here after login (this is the Redirect URL each user sets in their Kite app).
     * Exchanges the request token using the account's stored key and secret, saves the access token,
     * and sends the browser back to the dashboard.
     */
    @GetMapping("/api/kite/callback")
    public RedirectView callback(@RequestParam(required = false) String status,
                                 @RequestParam(name = "request_token", required = false) String requestToken,
                                 HttpServletRequest request,
                                 HttpServletResponse response) {
        Optional<PendingLogin> pending = sessionService.takePendingLogin(request, response);

        if (!"success".equals(status) || requestToken == null || requestToken.isBlank()) {
            return new RedirectView(frontendUrl + "/?login=cancelled");
        }
        if (pending.isEmpty()) {
            return new RedirectView(frontendUrl + "/?login=expired");
        }

        // Re-read so a key change made after the login started is used.
        Optional<AppUser> found = users.findById(pending.get().getAccount().getId());
        if (found.isEmpty()) {
            return new RedirectView(frontendUrl + "/?login=expired");
        }
        AppUser account = found.get();
        String apiKey = account.getApiKey();

        Map<?, ?> data;
        try {
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("api_key", apiKey);
            form.add("request_token", requestToken);
            form.add("checksum", sha256(apiKey + requestToken + crypto.decrypt(account.getApiSecretEnc())));

            Map<?, ?> body = kite.post()
                    .uri("/session/token")
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(Map.class);

            if (body == null || !(body.get("data") instanceof Map<?, ?> d)) {
                throw new IllegalStateException("Kite session response missing data");
            }
            data = d;
        } catch (HttpClientErrorException e) {
            // Most often a wrong API secret.
            log.warn("Kite token exchange rejected for api key {}: {}", apiKey, e.getStatusCode());
            return new RedirectView(frontendUrl + "/?login=bad-secret");
        } catch (Exception e) {
            log.warn("Kite token exchange failed for api key {}", apiKey, e);
            return new RedirectView(frontendUrl + "/?login=failed");
        }

        if (!(data.get("user_id") instanceof String userId)
                || !(data.get("access_token") instanceof String accessToken)) {
            log.warn("Kite session response missing user_id or access_token");
            return new RedirectView(frontendUrl + "/?login=failed");
        }

        // The username must be the Zerodha ID this person actually logs in as.
        if (!userId.equalsIgnoreCase(account.getUsername())) {
            log.warn("Zerodha login as {} does not match account {}", userId, account.getUsername());
            if (account.getKiteUserId() == null) {
                // Never verified, so whoever registered it doesn't own that Zerodha ID: remove it.
                accountService.delete(account);
                sessionService.endSession(request, response);
                return new RedirectView(frontendUrl + "/?login=id-mismatch-removed");
            }
            return new RedirectView(frontendUrl + "/?login=id-mismatch");
        }

        account.setKiteUserId(userId);
        account.setKiteUserName(data.get("user_name") instanceof String n ? n : null);
        account.setEmail(data.get("email") instanceof String e ? e : null);
        account.setAccessTokenEnc(crypto.encrypt(accessToken));
        account.setTokenIssuedAt(Instant.now());
        users.save(account);

        return new RedirectView(frontendUrl + "/?login=connected");
    }

    /**
     * Holdings for the logged-in user only, fetched with their own API key and token.
     * 401 = not signed in; 428 = signed in, but not connected to Zerodha today (connect needed).
     */
    @GetMapping("/api/kite/holdings")
    public Object holdings(HttpServletRequest request) {
        AppUser user = requireUser(request);
        if (user.getAccessTokenEnc() == null || user.getApiKey() == null) {
            throw reconnectNeeded();
        }

        try {
            return kite.get()
                    .uri("/portfolio/holdings")
                    .header("Authorization",
                            "token " + user.getApiKey() + ":" + crypto.decrypt(user.getAccessTokenEnc()))
                    .retrieve()
                    .body(Map.class);
        } catch (HttpClientErrorException.Forbidden | HttpClientErrorException.Unauthorized e) {
            // Kite tokens expire daily; forget it so the user is asked to reconnect.
            user.setAccessTokenEnc(null);
            users.save(user);
            throw reconnectNeeded();
        } catch (Exception e) {
            log.warn("Fetching holdings failed for {}", user.getKiteUserId(), e);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to fetch holdings from Zerodha");
        }
    }

    private ResponseStatusException reconnectNeeded() {
        return new ResponseStatusException(HttpStatus.PRECONDITION_REQUIRED,
                "Connect to Zerodha to see your holdings.");
    }

    private AppUser requireUser(HttpServletRequest request) {
        return sessionService.currentUser(request)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not signed in"));
    }

    private static String sha256(String value) throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(hash);
    }
}
