package vn.aicf.mobile.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
        String dataDir,
        String frontendDir,
        Jwt jwt,
        List<String> corsOrigins,
        Firebase firebase,
        Ai ai,
        boolean seedDemoUsers) {

    public record Jwt(String secret, int ttlHours) {
    }

    public record Firebase(String credentialsFile) {
    }

    public record Ai(String geminiApiKey, String geminiModel) {
    }
}
