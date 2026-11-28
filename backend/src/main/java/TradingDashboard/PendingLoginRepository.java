package TradingDashboard;

import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface PendingLoginRepository extends JpaRepository<PendingLogin, String> {

    @Modifying
    @Transactional
    @Query("delete from PendingLogin p where p.expiresAt < :now")
    int deleteExpired(Instant now);

    @Modifying
    @Transactional
    @Query("delete from PendingLogin p where p.account.id = :accountId")
    int deleteByAccountId(Long accountId);
}
