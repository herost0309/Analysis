package com.chatplatform.auth.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

/**
 * Rate Limiting Service
 * Provides rate limiting for authentication endpoints
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RateLimitService {

    private final StringRedisTemplate redisTemplate;

    // Rate limit configurations
    private static final String LOGIN_RATE_PREFIX = "ratelimit:login:";
    private static final String REGISTER_RATE_PREFIX = "ratelimit:register:";
    private static final String GLOBAL_REGISTER_PREFIX = "ratelimit:register:global:";

    // Limits
    private static final int LOGIN_MAX_ATTEMPTS = 5;
    private static final int LOGIN_WINDOW_SECONDS = 300; // 5 minutes

    private static final int REGISTER_MAX_ATTEMPTS = 3;
    private static final int REGISTER_WINDOW_SECONDS = 3600; // 1 hour

    private static final int GLOBAL_REGISTER_MAX = 100;
    private static final int GLOBAL_REGISTER_WINDOW_SECONDS = 3600; // 1 hour

    /**
     * Check if login is rate limited for the given identifier
     * @param identifier IP address or username
     * @return true if rate limited, false if allowed
     */
    public boolean isLoginRateLimited(String identifier) {
        return checkRateLimit(LOGIN_RATE_PREFIX + identifier, LOGIN_MAX_ATTEMPTS, LOGIN_WINDOW_SECONDS);
    }

    /**
     * Record a login attempt
     * @param identifier IP address or username
     */
    public void recordLoginAttempt(String identifier) {
        incrementCounter(LOGIN_RATE_PREFIX + identifier, LOGIN_WINDOW_SECONDS);
    }

    /**
     * Check if registration is rate limited for the given IP
     * @param ipAddress client IP address
     * @return true if rate limited, false if allowed
     */
    public boolean isRegisterRateLimited(String ipAddress) {
        // Check both per-IP and global rate limits
        return checkRateLimit(REGISTER_RATE_PREFIX + ipAddress, REGISTER_MAX_ATTEMPTS, REGISTER_WINDOW_SECONDS)
                || checkRateLimit(GLOBAL_REGISTER_PREFIX, GLOBAL_REGISTER_MAX, GLOBAL_REGISTER_WINDOW_SECONDS);
    }

    /**
     * Record a registration attempt
     * @param ipAddress client IP address
     */
    public void recordRegisterAttempt(String ipAddress) {
        incrementCounter(REGISTER_RATE_PREFIX + ipAddress, REGISTER_WINDOW_SECONDS);
        incrementCounter(GLOBAL_REGISTER_PREFIX, GLOBAL_REGISTER_WINDOW_SECONDS);
    }

    /**
     * Get remaining attempts for login
     * @param identifier IP address or username
     * @return remaining attempts, or -1 if not limited
     */
    public long getRemainingLoginAttempts(String identifier) {
        String key = LOGIN_RATE_PREFIX + identifier;
        String value = redisTemplate.opsForValue().get(key);
        if (value == null) {
            return LOGIN_MAX_ATTEMPTS;
        }
        long attempts = Long.parseLong(value);
        return Math.max(0, LOGIN_MAX_ATTEMPTS - attempts);
    }

    /**
     * Get remaining time for rate limit in seconds
     * @param type "login" or "register"
     * @param identifier IP address or username
     * @return remaining seconds, or 0 if not limited
     */
    public long getRemainingTime(String type, String identifier) {
        String prefix = "login".equals(type) ? LOGIN_RATE_PREFIX : REGISTER_RATE_PREFIX;
        String key = prefix + identifier;
        Long ttl = redisTemplate.getExpire(key, TimeUnit.SECONDS);
        return ttl != null && ttl > 0 ? ttl : 0;
    }

    /**
     * Reset rate limit for an identifier (e.g., after successful login)
     * @param identifier IP address or username
     */
    public void resetLoginRateLimit(String identifier) {
        redisTemplate.delete(LOGIN_RATE_PREFIX + identifier);
    }

    /**
     * Clear all rate limits (for testing)
     */
    public void clearAllLimits() {
        var keys = redisTemplate.keys("ratelimit:*");
        if (keys != null && !keys.isEmpty()) {
            redisTemplate.delete(keys);
        }
    }

    private boolean checkRateLimit(String key, int maxAttempts, int windowSeconds) {
        String value = redisTemplate.opsForValue().get(key);
        if (value == null) {
            return false;
        }
        long attempts = Long.parseLong(value);
        return attempts >= maxAttempts;
    }

    private void incrementCounter(String key, int windowSeconds) {
        String value = redisTemplate.opsForValue().get(key);
        if (value == null) {
            redisTemplate.opsForValue().set(key, "1", windowSeconds, TimeUnit.SECONDS);
        } else {
            redisTemplate.opsForValue().increment(key);
        }
    }
}
