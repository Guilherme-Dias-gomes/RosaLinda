package br.com.loja.erp.config;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
        String timezone,
        Security security,
        Cors cors,
        Sales sales,
        Bootstrap bootstrap,
        Request request) {

    public record Security(String jwtSecret, Duration tokenTtl, boolean cookieSecure,
                           int loginMaxAttempts, Duration loginLockDuration) {}

    public record Cors(List<String> allowedOrigins) {}

    public record Sales(BigDecimal sellerMaxDiscountPercent, int maxInstallments) {}

    public record Bootstrap(String adminEmail, String adminPassword, String adminName) {}

    public record Request(long maxBodyBytes) {}
}
