package com.chatplatform.gateway.service;

import com.chatplatform.common.util.JsonUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Auth Validation Service
 * Validates JWT tokens with auth service and caches results in Redis
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthValidationService {

    @Value("${auth.service.url:http://localhost:8081}")
    private String authServiceUrl;

    private final RestTemplate restTemplate;
    private final StringRedisTemplate redisTemplate;

    private static final String TOKEN_CACHE_PREFIX = "token:cache:";
    private static final String TOKEN_BLACKLIST_PREFIX = "token:blacklist:";
    private static final long TOKEN_CACHE_TTL = 300; // 5 minutes
    private static final long BLACKLIST_TTL = 86400; // 24 hours

    /**
     * Validate token with auth service
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> validateToken(String token) {
        if (token == null || token.isEmpty()) {
            log.warn("Empty token provided for validation");
            return null;
        }

        // Generate secure cache key
        String cacheKey = generateSecureCacheKey(token);

        // Check if token is blacklisted
        if (isTokenBlacklisted(cacheKey)) {
            log.warn("Token is blacklisted");
            return null;
        }

        // Check cache first
        String cachedInfo = redisTemplate.opsForValue().get(cacheKey);

        if (cachedInfo != null) {
            log.debug("Token found in cache");
            try {
                return JsonUtils.fromJson(cachedInfo, Map.class);
            } catch (Exception e) {
                log.warn("Failed to parse cached token info, re-validating", e);
                // Continue to re-validate
            }
        }

        // Validate with auth service
        try {
            String url = authServiceUrl + "/api/v1/auth/validate";
            Map<String, String> request = new HashMap<>();
            request.put("token", token);

            @SuppressWarnings("unchecked")
            Map<String, Object> response = restTemplate.postForObject(url, request, Map.class);

            if (response != null && Boolean.TRUE.equals(response.get("success"))) {
                Map<String, Object> data = (Map<String, Object>) response.get("data");

                if (data != null && Boolean.TRUE.equals(data.get("valid"))) {
                    // Cache the result
                    redisTemplate.opsForValue().set(
                            cacheKey,
                            JsonUtils.toJson(data),
                            TOKEN_CACHE_TTL,
                            TimeUnit.SECONDS
                    );

                    return data;
                }
            }

            log.warn("Token validation failed");
            return null;

        } catch (Exception e) {
            log.error("Failed to validate token with auth service: {}", e.getMessage());

            // If auth service is unavailable, check if we have a cached valid result
            // This provides resilience during auth service outages
            if (cachedInfo != null) {
                log.warn("Auth service unavailable, using cached token info");
                return JsonUtils.fromJson(cachedInfo, Map.class);
            }

            return null;
        }
    }

    /**
     * Invalidate token cache
     */
    public void invalidateTokenCache(String token) {
        if (token == null || token.isEmpty()) {
            return;
        }
        String cacheKey = generateSecureCacheKey(token);
        redisTemplate.delete(cacheKey);
        log.debug("Token cache invalidated");
    }

    /**
     * Blacklist a token (e.g., on logout)
     */
    public void blacklistToken(String token) {
        if (token == null || token.isEmpty()) {
            return;
        }
        String cacheKey = generateSecureCacheKey(token);
        String blacklistKey = TOKEN_BLACKLIST_PREFIX + cacheKey.substring(TOKEN_CACHE_PREFIX.length());

        // Add to blacklist
        redisTemplate.opsForValue().set(
                blacklistKey,
                String.valueOf(System.currentTimeMillis()),
                BLACKLIST_TTL,
                TimeUnit.SECONDS
        );

        // Remove from cache
        redisTemplate.delete(cacheKey);

        log.info("Token blacklisted");
    }

    /**
     * Check if token is blacklisted
     */
    public boolean isTokenBlacklisted(String token) {
        if (token == null || token.isEmpty()) {
            return true;
        }
        String cacheKey = generateSecureCacheKey(token);
        String blacklistKey = TOKEN_BLACKLIST_PREFIX + cacheKey.substring(TOKEN_CACHE_PREFIX.length());
        return Boolean.TRUE.equals(redisTemplate.hasKey(blacklistKey));
    }

    /**
     * Generate a secure cache key using SHA-256 hash
     * This prevents hash collisions that could occur with hashCode()
     */
    private String generateSecureCacheKey(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            // Use Base64 URL-safe encoding for the key
            String hashStr = Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
            return TOKEN_CACHE_PREFIX + hashStr;
        } catch (NoSuchAlgorithmException e) {
            // Fallback to a less secure but still better than hashCode method
            log.warn("SHA-256 not available, using alternative key generation");
            return TOKEN_CACHE_PREFIX + "alt_" + Integer.toHexString(token.hashCode()) +
                    "_" + token.length();
        }
    }

    /**
     * Check if token cache is healthy
     */
    public boolean isCacheHealthy() {
        try {
            String testKey = TOKEN_CACHE_PREFIX + "health_check";
            redisTemplate.opsForValue().set(testKey, "ok", 10, TimeUnit.SECONDS);
            String value = redisTemplate.opsForValue().get(testKey);
            redisTemplate.delete(testKey);
            return "ok".equals(value);
        } catch (Exception e) {
            log.error("Redis cache health check failed", e);
            return false;
        }
    }
}
