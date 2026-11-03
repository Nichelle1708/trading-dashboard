
package TradingDashboard;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

@RestController
@CrossOrigin(origins = "http://localhost:5173")
public class KiteController {

    @Value("${kite.api.key:}")
    private String apiKey;
    @Value("${kite.api.secret:}")
    private String apiSecret;

    private String accessToken;
    @org.springframework.web.bind.annotation.GetMapping("/api/kite/check")
    public String checkApiKey() {
        return apiKey == null || apiKey.isBlank()
                ? "API KEY IS EMPTY"
                : "API KEY IS LOADED";
    }

    @GetMapping("/api/kite/login")
    public org.springframework.web.servlet.view.RedirectView getLoginUrl() {
        if (apiKey.isBlank()) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
                    "Kite API key is not configured"
            );
        }

        String loginUrl =
                "https://kite.zerodha.com/connect/login?v=3&api_key=" + apiKey;

        return new org.springframework.web.servlet.view.RedirectView(loginUrl);
    }
    


    @GetMapping("/api/kite/callback")
    public String handleCallback(
            @org.springframework.web.bind.annotation.RequestParam(
                    required = false) String status,
            @org.springframework.web.bind.annotation.RequestParam(
                    name = "request_token", required = false) String requestToken) {

        if (!"success".equals(status) || requestToken == null
                || requestToken.isBlank()) {
            return "Kite login was not completed. Status: " + status;
        }

        if (apiKey.isBlank() || apiSecret.isBlank()) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
                    "Kite API credentials are not configured");
        }

        try {
            String checksum = sha256(apiKey + requestToken + apiSecret);

            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("api_key", apiKey);
            form.add("request_token", requestToken);
            form.add("checksum", checksum);

            Map<?, ?> response = RestClient.create()
                    .post()
                    .uri("https://api.kite.trade/session/token")
                    .header("X-Kite-Version", "3")
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(Map.class);

            if (response == null || !(response.get("data") instanceof Map<?, ?> data)
                    || !(data.get("access_token") instanceof String token)) {
                throw new IllegalStateException("Kite access token missing");
            }

            this.accessToken = token;
            return "Kite login successful. Access token received.";

        } catch (Exception e) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_GATEWAY,
                    "Kite token exchange failed. Check application logs.");
        }
    }
    private String sha256(String value) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));

        StringBuilder hex = new StringBuilder();
        for (byte b : hash) {
            hex.append(String.format("%02x", b & 0xff));
        }
        return hex.toString();
    }
    @GetMapping("/api/kite/holdings")
    public Object getHoldings() {
        if (accessToken == null || accessToken.isBlank()) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.UNAUTHORIZED,
                    "Please log in to Zerodha first"
            );
        }

        try {
            return RestClient.create()
                    .get()
                    .uri("https://api.kite.trade/portfolio/holdings")
                    .header("X-Kite-Version", "3")
                    .header("Authorization", "token " + apiKey + ":" + accessToken)
                    .retrieve()
                    .body(Map.class);

        } catch (Exception e) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_GATEWAY,
                    "Unable to fetch holdings from Zerodha"
            );
        }
    }
}
