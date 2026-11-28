package TradingDashboard;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private final AppUserRepository accounts;
    private final UserSessionRepository sessions;
    private final PendingLoginRepository pendingLogins;

    public AccountService(AppUserRepository accounts, UserSessionRepository sessions,
                          PendingLoginRepository pendingLogins) {
        this.accounts = accounts;
        this.sessions = sessions;
        this.pendingLogins = pendingLogins;
    }

    /** Removes an account together with its sessions and any login in progress. */
    @Transactional
    public void delete(AppUser account) {
        sessions.deleteByAccountId(account.getId());
        pendingLogins.deleteByAccountId(account.getId());
        accounts.deleteById(account.getId());
        accounts.flush();
    }
}
