package com.chatplatform.gateway.service;

import com.chatplatform.common.constants.ServiceConstants;
import com.chatplatform.common.dto.SessionContext;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Session Manager Service
 * Manages WebSocket sessions and their mappings with cleanup and monitoring
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SessionManager {

    private final StringRedisTemplate redisTemplate;

    // Local session storage (sessionId -> SessionContext)
    private final Map<String, SessionContext> localSessions = new ConcurrentHashMap<>();

    // Local connection mapping (sessionId -> principal name)
    private final Map<String, String> connectionMappings = new ConcurrentHashMap<>();

    // Session activity tracking (sessionId -> last activity timestamp)
    private final Map<String, Long> sessionActivity = new ConcurrentHashMap<>();

    // Configuration
    private static final long SESSION_TIMEOUT = 3600; // 1 hour
    private static final int MAX_LOCAL_SESSIONS = 10000; // Maximum local sessions
    private static final long CLEANUP_INTERVAL = 60000; // 1 minute
    private static final long INACTIVITY_TIMEOUT = 1800000; // 30 minutes

    // Metrics
    private final AtomicInteger totalConnections = new AtomicInteger(0);
    private final AtomicInteger totalDisconnections = new AtomicInteger(0);

    /**
     * Initialize session manager
     */
    @PostConstruct
    public void init() {
        log.info("SessionManager initialized with max local sessions: {}", MAX_LOCAL_SESSIONS);
    }

    /**
     * Cleanup on shutdown
     */
    @PreDestroy
    public void shutdown() {
        log.info("SessionManager shutting down, cleaning up {} local sessions", localSessions.size());

        // Remove all sessions from Redis
        for (String sessionId : localSessions.keySet()) {
            try {
                cleanupSession(sessionId);
            } catch (Exception e) {
                log.warn("Error cleaning up session {} during shutdown: {}", sessionId, e.getMessage());
            }
        }

        log.info("SessionManager shutdown complete. Total connections: {}, Total disconnections: {}",
                totalConnections.get(), totalDisconnections.get());
    }

    /**
     * Register a new session
     */
    public void registerSession(String sessionId, SessionContext context) {
        // Check if we've reached max capacity
        if (localSessions.size() >= MAX_LOCAL_SESSIONS) {
            log.warn("Maximum local sessions reached ({}), triggering cleanup", MAX_LOCAL_SESSIONS);
            cleanupInactiveSessions();
        }

        // Check for existing session for same user
        if (context.getUserId() != null) {
            String existingSessionId = getSessionIdForUser(context.getUserId());
            if (existingSessionId != null && !existingSessionId.equals(sessionId)) {
                log.info("User {} has existing session {}, replacing with new session {}",
                        context.getUserId(), existingSessionId, sessionId);
                removeSession(existingSessionId);
            }
        }

        // Store locally
        localSessions.put(sessionId, context);
        sessionActivity.put(sessionId, System.currentTimeMillis());

        // Store in Redis
        String key = ServiceConstants.REDIS_SESSION_PREFIX + sessionId;
        redisTemplate.opsForValue().set(
                key,
                toJson(context),
                SESSION_TIMEOUT,
                TimeUnit.SECONDS
        );

        // Store connection mapping
        if (context.getUserId() != null) {
            String connKey = ServiceConstants.REDIS_CONN_PREFIX + context.getUserId();
            redisTemplate.opsForValue().set(connKey, sessionId, SESSION_TIMEOUT, TimeUnit.SECONDS);
            connectionMappings.put(sessionId, context.getUserId());
        }

        totalConnections.incrementAndGet();
        log.info("Session registered: sessionId={}, userId={}, tenantId={}, totalActive={}",
                sessionId, context.getUserId(), context.getTenantId(), localSessions.size());
    }

    /**
     * Get session by ID
     */
    public SessionContext getSession(String sessionId) {
        // Check local first
        SessionContext context = localSessions.get(sessionId);
        if (context != null) {
            return context;
        }

        // Check Redis
        String key = ServiceConstants.REDIS_SESSION_PREFIX + sessionId;
        String json = redisTemplate.opsForValue().get(key);
        if (json != null) {
            context = fromJson(json);
            // Cache locally
            if (localSessions.size() < MAX_LOCAL_SESSIONS) {
                localSessions.put(sessionId, context);
            }
            return context;
        }

        return null;
    }

    /**
     * Get session ID for a user
     */
    public String getSessionIdForUser(String userId) {
        String key = ServiceConstants.REDIS_CONN_PREFIX + userId;
        return redisTemplate.opsForValue().get(key);
    }

    /**
     * Remove session
     */
    public void removeSession(String sessionId) {
        cleanupSession(sessionId);
        totalDisconnections.incrementAndGet();
    }

    /**
     * Internal cleanup method
     */
    private void cleanupSession(String sessionId) {
        // Get user ID before removing
        String userId = connectionMappings.remove(sessionId);

        // Remove from local storage
        localSessions.remove(sessionId);
        sessionActivity.remove(sessionId);

        // Remove from Redis
        redisTemplate.delete(ServiceConstants.REDIS_SESSION_PREFIX + sessionId);

        if (userId != null) {
            redisTemplate.delete(ServiceConstants.REDIS_CONN_PREFIX + userId);
        }

        log.debug("Session cleaned up: sessionId={}, userId={}, remainingSessions={}",
                sessionId, userId, localSessions.size());
    }

    /**
     * Refresh session TTL
     */
    public void refreshSession(String sessionId) {
        String key = ServiceConstants.REDIS_SESSION_PREFIX + sessionId;
        redisTemplate.expire(key, SESSION_TIMEOUT, TimeUnit.SECONDS);

        // Update local activity tracking
        sessionActivity.put(sessionId, System.currentTimeMillis());

        SessionContext context = localSessions.get(sessionId);
        if (context != null && context.getUserId() != null) {
            String connKey = ServiceConstants.REDIS_CONN_PREFIX + context.getUserId();
            redisTemplate.expire(connKey, SESSION_TIMEOUT, TimeUnit.SECONDS);
        }
    }

    /**
     * Get all active sessions count
     */
    public int getActiveSessionCount() {
        return localSessions.size();
    }

    /**
     * Get session statistics
     */
    public SessionStats getStats() {
        return new SessionStats(
                localSessions.size(),
                totalConnections.get(),
                totalDisconnections.get(),
                connectionMappings.size()
        );
    }

    /**
     * Scheduled cleanup of inactive sessions
     */
    @Scheduled(fixedRate = CLEANUP_INTERVAL)
    public void cleanupInactiveSessions() {
        long now = System.currentTimeMillis();
        int cleaned = 0;

        // Find and remove inactive sessions
        for (Map.Entry<String, Long> entry : sessionActivity.entrySet()) {
            String sessionId = entry.getKey();
            long lastActivity = entry.getValue();

            if (now - lastActivity > INACTIVITY_TIMEOUT) {
                cleanupSession(sessionId);
                cleaned++;
            }
        }

        // Also check for sessions in local but not active recently
        for (String sessionId : localSessions.keySet()) {
            if (!sessionActivity.containsKey(sessionId)) {
                // No activity recorded, check if session is old
                SessionContext context = localSessions.get(sessionId);
                if (context != null && context.getCreatedAt() != null) {
                    long createdAt = context.getCreatedAt().toEpochMilli();
                    if (now - createdAt > INACTIVITY_TIMEOUT) {
                        cleanupSession(sessionId);
                        cleaned++;
                    }
                }
            }
        }

        if (cleaned > 0) {
            log.info("Cleaned up {} inactive sessions, remaining: {}", cleaned, localSessions.size());
        }
    }

    /**
     * Check if a session is active
     */
    public boolean isSessionActive(String sessionId) {
        return localSessions.containsKey(sessionId);
    }

    /**
     * Get session activity timestamp
     */
    public Long getLastActivity(String sessionId) {
        return sessionActivity.get(sessionId);
    }

    private String toJson(SessionContext context) {
        return com.chatplatform.common.util.JsonUtils.toJson(context);
    }

    private SessionContext fromJson(String json) {
        return com.chatplatform.common.util.JsonUtils.fromJson(json, SessionContext.class);
    }

    /**
     * Session statistics
     */
    public record SessionStats(
            int activeSessions,
            int totalConnections,
            int totalDisconnections,
            int uniqueUsers
    ) {}
}
