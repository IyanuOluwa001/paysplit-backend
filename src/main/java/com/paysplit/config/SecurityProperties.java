package com.paysplit.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("paysplit.security")
public record SecurityProperties(
        String jwtSecret,
        Duration accessTokenTtl,
        Duration refreshTokenTtl,
        String accountEncryptionKey,
        List<String> corsAllowedOrigins,
        long maxRequestBytes,
        int authRateLimitPerMinute) {
}
