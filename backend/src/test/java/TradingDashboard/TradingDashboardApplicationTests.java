package TradingDashboard;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
		"kite.api.key=test-api-key",
		"kite.api.secret=test-api-secret"
})
class TradingDashboardApplicationTests {

	@Test
	void contextLoads() {
	}

}
