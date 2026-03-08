package com.chatplatform.agent.service;

import com.chatplatform.common.constants.ServiceConstants;
import com.chatplatform.common.dto.ChatMessage;
import com.chatplatform.common.util.JsonUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * Message Bridge Service
 * Bridges messages between users (via WebSocket) and Genesys agents
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MessageBridgeService {

    private final GenesysConnectionPool connectionPool;
    private final StringRedisTemplate redisTemplate;

    /**
     * Forward user message to Genesys agent
     */
    public void forwardToAgent(String userSessionId, String message) {
        GenesysWebSocketClient client = connectionPool.acquireConnection(userSessionId);
        if (client == null) {
            log.warn("No Genesys connection available for session: {}", userSessionId);
            return;
        }

        client.sendMessage(userSessionId, message);
        log.info("Forwarded message to Genesys for session: {}", userSessionId);
    }

    /**
     * Handle incoming message from Genesys agent
     * Forward to user via Redis Pub/Sub
     */
    public void onAgentMessage(GenesysMessage message) {
        String userSessionId = message.getUserSessionId();

        ChatMessage chatMessage = ChatMessage.builder()
                .messageId(java.util.UUID.randomUUID().toString())
                .sessionId(userSessionId)
                .content(message.getContent())
                .senderType(ServiceConstants.SENDER_AGENT)
                .senderId(message.getAgentId())
                .messageType(ServiceConstants.MSG_TYPE_CHAT)
                .timestamp(Instant.now())
                .build();

        // Publish to Redis for gateway to deliver to user
        String json = JsonUtils.toJson(chatMessage);
        redisTemplate.convertAndSend(ServiceConstants.CHANNEL_AGENT_MESSAGES, json);

        log.info("Published agent message to Redis for session: {}", userSessionId);
    }

    /**
     * Genesys Message DTO
     */
    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class GenesysMessage {
        private String userSessionId;
        private String agentId;
        private String content;
        private Instant timestamp;
    }
}
