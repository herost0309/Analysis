package com.chatplatform.auth.service;

import com.chatplatform.auth.config.JwtProperties;
import com.chatplatform.auth.dto.TokenResponse;
import com.chatplatform.auth.dto.ValidateTokenResponse;
import com.chatplatform.common.constants.ServiceConstants;
import com.chatplatform.common.exception.AuthenticationException;
import com.chatplatform.common.util.JwtUtils;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * JWT Token Service
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class JwtService {

    private final JwtProperties jwtProperties;
    private final StringRedisTemplate redisTemplate;

    private static final String TOKEN_TYPE_ACCESS = "access";
    private static final String TOKEN_TYPE_REFRESH = "refresh";

    /**
     * Generate access and refresh tokens for a user
     */
    public TokenResponse generateTokens(String userId, String tenantId) {
        // Generate access token
        String accessToken = generateAccessToken(userId, tenantId);

        // Generate refresh token
        String refreshToken = generateRefreshToken(userId, tenantId);

        return TokenResponse.of(
                accessToken,
                refreshToken,
                jwtProperties.getAccessTokenExpiration()
        );
    }

    /**
     * Generate access token
     */
    private String generateAccessToken(String userId, String tenantId) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("type", TOKEN_TYPE_ACCESS);
        claims.put("tenantId", tenantId);
        claims.put("jti", UUID.randomUUID().toString());

        return JwtUtils.generateToken(
                userId,
                claims,
                jwtProperties.getSecret(),
                jwtProperties.getAccessTokenExpiration()
        );
    }

    /**
     * Generate refresh token
     */
    private String generateRefreshToken(String userId, String tenantId) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("type", TOKEN_TYPE_REFRESH);
        claims.put("tenantId", tenantId);
        claims.put("jti", UUID.randomUUID().toString());

        String refreshToken = JwtUtils.generateToken(
                userId,
                claims,
                jwtProperties.getSecret(),
                jwtProperties.getRefreshTokenExpiration()
        );

        // Store refresh token in Redis
        String key = "refresh:" + userId + ":" + tenantId;
        redisTemplate.opsForValue().set(
                key,
                refreshToken,
                jwtProperties.getRefreshTokenExpiration(),
                TimeUnit.SECONDS
        );

        return refreshToken;
    }

    /**
     * Validate token and return user info
     */
    public ValidateTokenResponse validateToken(String token) {
        try {
            // Check if token is blacklisted
            if (isTokenBlacklisted(token)) {
                log.warn("Token is blacklisted");
                return ValidateTokenResponse.invalid();
            }

            // Parse and validate token
            Claims claims = JwtUtils.parseToken(token, jwtProperties.getSecret());

            String userId = claims.getSubject();
            String tenantId = claims.get("tenantId", String.class);
            Instant expiresAt = claims.getExpiration().toInstant();

            // Build response with claims
            Map<String, Object> claimsMap = new HashMap<>();
            claims.forEach(claimsMap::put);

            return ValidateTokenResponse.valid(userId, tenantId, expiresAt, claimsMap);

        } catch (Exception e) {
            log.error("Token validation failed: {}", e.getMessage());
            return ValidateTokenResponse.invalid();
        }
    }

    /**
     * Refresh access token using refresh token
     */
    public TokenResponse refreshToken(String refreshToken) {
        try {
            // Validate refresh token
            Claims claims = JwtUtils.parseToken(refreshToken, jwtProperties.getSecret());

            String tokenType = claims.get("type", String.class);
            if (!TOKEN_TYPE_REFRESH.equals(tokenType)) {
                throw new AuthenticationException("Invalid refresh token");
            }

            String userId = claims.getSubject();
            String tenantId = claims.get("tenantId", String.class);

            // Check if refresh token exists in Redis
            String key = "refresh:" + userId + ":" + tenantId;
            String storedToken = redisTemplate.opsForValue().get(key);

            if (!refreshToken.equals(storedToken)) {
                throw new AuthenticationException("Refresh token has been revoked");
            }

            // Generate new tokens
            return generateTokens(userId, tenantId);

        } catch (AuthenticationException e) {
            throw e;
        } catch (Exception e) {
            log.error("Token refresh failed: {}", e.getMessage());
            throw new AuthenticationException("Invalid or expired refresh token", e);
        }
    }

    /**
     * Revoke token (add to blacklist)
     */
    public void revokeToken(String token) {
        blacklistToken(token);
    }

    /**
     * Blacklist a token (public method for logout)
     */
    public void blacklistToken(String token) {
        if (token == null || token.isEmpty()) {
            return;
        }
        try {
            Claims claims = JwtUtils.parseToken(token, jwtProperties.getSecret());
            String jti = claims.get("jti", String.class);
            Instant expiresAt = claims.getExpiration().toInstant();

            // Calculate TTL
            long ttl = Instant.now().until(expiresAt, java.time.temporal.ChronoUnit.SECONDS);
            if (ttl > 0) {
                String key = ServiceConstants.REDIS_TOKEN_BLACKLIST_PREFIX + jti;
                redisTemplate.opsForValue().set(key, "revoked", ttl, TimeUnit.SECONDS);
                log.debug("Token blacklisted: jti={}, ttl={}s", jti, ttl);
            }
        } catch (Exception e) {
            // Token may be invalid or expired, which is fine for blacklisting
            log.debug("Could not blacklist token (may be expired): {}", e.getMessage());
        }
    }

    /**
     * Check if token is blacklisted
     */
    private boolean isTokenBlacklisted(String token) {
        try {
            String jti = JwtUtils.parseToken(token, jwtProperties.getSecret())
                    .get("jti", String.class);
            String key = ServiceConstants.REDIS_TOKEN_BLACKLIST_PREFIX + jti;
            return Boolean.TRUE.equals(redisTemplate.hasKey(key));
        } catch (Exception e) {
            return true;
        }
    }

    /**
     * Logout - revoke all tokens for a user
     */
    public void logout(String userId, String tenantId) {
        String key = "refresh:" + userId + ":" + tenantId;
        redisTemplate.delete(key);
        log.info("User logged out: userId={}, tenantId={}", userId, tenantId);
    }
}
