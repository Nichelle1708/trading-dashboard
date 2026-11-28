package TradingDashboard;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

/** A Zerodha login that has been started by a signed-in account and not yet finished. */
@Entity
@Table(name = "pending_logins")
public class PendingLogin {

    /** SHA-256 of the value in the browser's pending-login cookie. */
    @Id
    @Column(length = 64)
    private String tokenHash;

    @ManyToOne(optional = false)
    @JoinColumn(name = "account_id")
    private AppUser account;

    private Instant expiresAt;

    protected PendingLogin() {
    }

    public PendingLogin(String tokenHash, AppUser account, Instant expiresAt) {
        this.tokenHash = tokenHash;
        this.account = account;
        this.expiresAt = expiresAt;
    }

    public AppUser getAccount() { return account; }
    public Instant getExpiresAt() { return expiresAt; }
}
