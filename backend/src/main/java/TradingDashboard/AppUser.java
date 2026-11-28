package TradingDashboard;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * A dashboard account. People register with a username and password (BCrypt-hashed) and the
 * API key and secret of their own Kite Connect app. The secret and the daily Zerodha access token
 * are stored encrypted; see {@link CryptoService}.
 */
@Entity
@Table(name = "accounts")
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The person's Zerodha user ID, stored uppercase. Confirmed on their first Zerodha login. */
    @Column(nullable = false, unique = true, length = 32)
    private String username;

    @Column(nullable = false, length = 100)
    private String passwordHash;

    @Column(nullable = false, length = 64)
    private String apiKey;

    @Column(name = "api_secret_enc", nullable = false, length = 512)
    private String apiSecretEnc;

    /** Set after the first Zerodha login whose user ID matched the username; null until then. */
    @Column(length = 32)
    private String kiteUserId;
    private String kiteUserName;
    private String email;

    /** Kite access token (encrypted). Zerodha expires these daily, around 6 AM IST. */
    @Column(name = "access_token_enc", length = 1024)
    private String accessTokenEnc;

    private Instant tokenIssuedAt;
    private Instant createdAt;
    private Instant lastLoginAt;

    protected AppUser() {
    }

    public AppUser(String username, String passwordHash, String apiKey, String apiSecretEnc) {
        this.username = username;
        this.passwordHash = passwordHash;
        this.apiKey = apiKey;
        this.apiSecretEnc = apiSecretEnc;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getPasswordHash() { return passwordHash; }
    public String getApiKey() { return apiKey; }
    public String getApiSecretEnc() { return apiSecretEnc; }

    /** Changing the Kite app also invalidates the token issued by the old one. */
    public void setKiteApp(String apiKey, String apiSecretEnc) {
        this.apiKey = apiKey;
        this.apiSecretEnc = apiSecretEnc;
        this.accessTokenEnc = null;
    }

    public String getKiteUserId() { return kiteUserId; }
    public void setKiteUserId(String kiteUserId) { this.kiteUserId = kiteUserId; }
    public String getKiteUserName() { return kiteUserName; }
    public void setKiteUserName(String kiteUserName) { this.kiteUserName = kiteUserName; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getAccessTokenEnc() { return accessTokenEnc; }
    public void setAccessTokenEnc(String accessTokenEnc) { this.accessTokenEnc = accessTokenEnc; }
    public Instant getTokenIssuedAt() { return tokenIssuedAt; }
    public void setTokenIssuedAt(Instant tokenIssuedAt) { this.tokenIssuedAt = tokenIssuedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getLastLoginAt() { return lastLoginAt; }
    public void setLastLoginAt(Instant lastLoginAt) { this.lastLoginAt = lastLoginAt; }
}
