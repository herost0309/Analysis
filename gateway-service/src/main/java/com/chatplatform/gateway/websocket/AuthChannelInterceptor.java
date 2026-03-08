package com.chatplatform.gateway.websocket;

import com.chatplatform.common.constants.HttpHeaders;
import com.chatplatform.common.dto.SessionContext;
import com.chatplatform.gateway.service.AuthValidationService;
import com.chatplatform.gateway.service.SessionManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;

/**
 * Authentication Channel Interceptor for WebSocket connections
 * Handles CONNECT, DISCONNECT, and SUBSCRIBE commands
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuthChannelInterceptor implements ChannelInterceptor {

    private final AuthValidationService authValidationService;
    private final SessionManager sessionManager;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);

        if (accessor == null) {
            return message;
        }

        StompCommand command = accessor.getCommand();
        String sessionId = accessor.getSessionId();

        switch (command) {
            case CONNECT:
                return handleConnect(message, accessor);
            case DISCONNECT:
                return handleDisconnect(message, accessor, sessionId);
            case SUBSCRIBE:
                return handleSubscribe(message, accessor, sessionId);
            case UNSUBSCRIBE:
                return handleUnsubscribe(message, accessor, sessionId);
            default:
                return message;
        }
    }

    /**
     * Handle WebSocket CONNECT command
     */
    private Message<?> handleConnect(Message<?> message, StompHeaderAccessor accessor) {
        String token = extractToken(accessor);

        if (token == null) {
            log.warn("No token provided in WebSocket connection");
            throw new IllegalArgumentException("Authentication token required");
        }

        // Validate token with auth service
        Map<String, Object> userInfo = authValidationService.validateToken(token);

        if (userInfo == null) {
            log.warn("Invalid token in WebSocket connection");
            throw new IllegalArgumentException("Invalid authentication token");
        }

        // Extract user info
        String userId = (String) userInfo.get("userId");
        String tenantId = (String) userInfo.get("tenantId");
        String username = (String) userInfo.get("username");

        // Store user info in session attributes
        accessor.getSessionAttributes().put("userId", userId);
        accessor.getSessionAttributes().put("tenantId", tenantId);
        accessor.getSessionAttributes().put("username", username);
        accessor.getSessionAttributes().put("connectedAt", Instant.now().toEpochMilli());

        // Create and register session context
        SessionContext context = SessionContext.builder()
                .sessionId(accessor.getSessionId())
                .userId(userId)
                .tenantId(tenantId)
                .status("active")
                .createdAt(Instant.now())
                .metadata(Map.of("username", username != null ? username : ""))
                .build();

        sessionManager.registerSession(accessor.getSessionId(), context);

        log.info("WebSocket CONNECT: sessionId={}, userId={}, tenantId={}",
                accessor.getSessionId(), userId, tenantId);

        return message;
    }

    /**
     * Handle WebSocket DISCONNECT command
     */
    private Message<?> handleDisconnect(Message<?> message, StompHeaderAccessor accessor, String sessionId) {
        Map<String, Object> sessionAttributes = accessor.getSessionAttributes();

        if (sessionAttributes != null) {
            String userId = (String) sessionAttributes.get("userId");
            String tenantId = (String) sessionAttributes.get("tenantId");
            Long connectedAt = (Long) sessionAttributes.get("connectedAt");

            // Calculate session duration
            if (connectedAt != null) {
                long duration = Instant.now().toEpochMilli() - connectedAt;
                log.info("WebSocket DISCONNECT: sessionId={}, userId={}, tenantId={}, duration={}ms",
                        sessionId, userId, tenantId, duration);
            } else {
                log.info("WebSocket DISCONNECT: sessionId={}, userId={}, tenantId={}",
                        sessionId, userId, tenantId);
            }

            // Remove session from manager
            sessionManager.removeSession(sessionId);

            // Clear session attributes
            sessionAttributes.clear();
        }

        return message;
    }

    /**
     * Handle WebSocket SUBSCRIBE command
     */
    private Message<?> handleSubscribe(Message<?> message, StompHeaderAccessor accessor, String sessionId) {
        Map<String, Object> sessionAttributes = accessor.getSessionAttributes();

        if (sessionAttributes == null || sessionAttributes.get("userId") == null) {
            log.warn("Unauthorized SUBSCRIBE attempt from session: {}", sessionId);
            throw new IllegalArgumentException("Not authenticated");
        }

        String destination = accessor.getDestination();
        String userId = (String) sessionAttributes.get("userId");
        String tenantId = (String) sessionAttributes.get("tenantId");

        // Validate destination access
        if (destination != null && destination.startsWith("/user/")) {
            // User can only subscribe to their own destinations
            String[] parts = destination.split("/");
            if (parts.length > 2 && !parts[2].equals(userId)) {
                log.warn("User {} attempted to subscribe to another user's destination: {}",
                        userId, destination);
                throw new IllegalArgumentException("Access denied");
            }
        }

        // Validate tenant-specific destinations
        if (destination != null && destination.startsWith("/tenant/")) {
            String[] parts = destination.split("/");
            if (parts.length > 2 && !parts[2].equals(tenantId)) {
                log.warn("User {} attempted to subscribe to another tenant's destination: {}",
                        userId, destination);
                throw new IllegalArgumentException("Access denied");
            }
        }

        log.debug("WebSocket SUBSCRIBE: sessionId={}, userId={}, destination={}",
                sessionId, userId, destination);

        // Refresh session TTL on activity
        sessionManager.refreshSession(sessionId);

        return message;
    }

    /**
     * Handle WebSocket UNSUBSCRIBE command
     */
    private Message<?> handleUnsubscribe(Message<?> message, StompHeaderAccessor accessor, String sessionId) {
        String destination = accessor.getDestination();
        log.debug("WebSocket UNSUBSCRIBE: sessionId={}, destination={}", sessionId, destination);

        // Refresh session TTL on activity
        sessionManager.refreshSession(sessionId);

        return message;
    }

    /**
     * Extract token from STOMP headers
     */
    private String extractToken(StompHeaderAccessor accessor) {
        // Try Authorization header first
        String authHeader = accessor.getFirstNativeHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader != null && authHeader.startsWith(HttpHeaders.BEARER_PREFIX)) {
            return authHeader.substring(HttpHeaders.BEARER_PREFIX.length());
        }

        // Try token parameter
        String token = accessor.getFirstNativeHeader("token");
        if (token != null) {
            return token;
        }

        return null;
    }
}
