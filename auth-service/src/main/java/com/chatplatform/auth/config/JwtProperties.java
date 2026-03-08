package com.chatplatform.auth.config;

import com.chatplatform.common.util.JwtUtils;
import jakarta.annotation.PostConstruct;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * JWT Configuration Properties
 */
@Slf4j
@Data
@Component
@ConfigurationProperties(prefix = "jwt")
public class JwtProperties {

    /**
     * Secret key for JWT signing (must be at least 256 bits / 32 characters)
     */
    private String secret;

    /**
     * Access token expiration in seconds (default: 15 minutes for security)
     */
    private long accessTokenExpiration = 900; // 15 minutes

    /**
     * Refresh token expiration in seconds (default: 7 days)
     */
    private long refreshTokenExpiration = 604800; // 7 days

    /**
     * Token issuer
     */
    private String issuer = "chat-platform";

    /**
     * Whether to validate secret key on startup
     */
    private boolean validateOnStartup = true;

    /**
     * Validate configuration on startup
     */
    @PostConstruct
    public void validate() {
        if (!validateOnStartup) {
            log.warn("JWT secret validation is disabled. This is not recommended for production.");
            return;
        }

        if (secret == null || secret.trim().isEmpty()) {
            String generatedKey = JwtUtils.generateSecureSecretKey();
            log.error("JWT secret key is not configured. Please set the 'jwt.secret' property.");
            log.error("For development, you can use this generated key: {}", generatedKey);
            throw new IllegalStateException("JWT secret key is not configured. " +
                    "Please set 'jwt.secret' property with a secure random key of at least 32 characters.");
        }

        if (secret.length() < 32) {
            log.error("JWT secret key is too short ({} characters). Minimum required: 32 characters.", secret.length());
            throw new IllegalStateException("JWT secret key must be at least 32 characters (256 bits). " +
                    "Current length: " + secret.length());
        }

        // Warn about expiration times
        if (accessTokenExpiration > 3600) {
            log.warn("Access token expiration ({} seconds) is longer than recommended (900 seconds / 15 minutes). " +
                    "Consider using shorter-lived access tokens for better security.", accessTokenExpiration);
        }

        if (refreshTokenExpiration > 2592000) { // 30 days
            log.warn("Refresh token expiration ({} seconds) is longer than 30 days. " +
                    "This may pose a security risk if tokens are compromised.", refreshTokenExpiration);
        }

        log.info("JWT configuration validated successfully. Access token expires in {} seconds, " +
                "refresh token expires in {} seconds.", accessTokenExpiration, refreshTokenExpiration);
    }

    /**
     * Check if configuration is valid
     */
    public boolean isValid() {
        return secret != null && secret.length() >= 32;
    }
}
