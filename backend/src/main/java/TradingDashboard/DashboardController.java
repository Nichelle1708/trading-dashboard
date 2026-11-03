
package TradingDashboard;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class DashboardController {

    @GetMapping("/api/dashboard")
    public String getDashboard() {
        return "Trading Dashboard API is working!";
    }
}
