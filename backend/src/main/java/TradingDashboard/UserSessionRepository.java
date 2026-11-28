package TradingDashboard;

import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface UserSessionRepository extends JpaRepository<UserSession, String> {

    @Modifying
    @Transactional
    @Query("delete from UserSession s where s.expiresAt < :now")
    int deleteExpired(Instant now);

    @Modifying
    @Transactional
    @Query("delete from UserSession s where s.user.id = :accountId")
    int deleteByAccountId(Long accountId);
}
