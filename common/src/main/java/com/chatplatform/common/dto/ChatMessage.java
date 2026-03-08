package com.chatplatform.common.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Chat Message DTO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ChatMessage {

    private String messageId;
    private String sessionId;
    private String tenantId;
    private String userId;
    private String content;
    private String senderType;  // user, bot, agent, system
    private String senderId;
    private String messageType; // chat, typing, system
    private Instant timestamp;
    private Object metadata;

    /**
     * Create user message
     */
    public static ChatMessage userMessage(String sessionId, String tenantId, String userId, String content) {
        return ChatMessage.builder()
                .messageId(java.util.UUID.randomUUID().toString())
                .sessionId(sessionId)
                .tenantId(tenantId)
                .userId(userId)
                .content(content)
                .senderType("user")
                .senderId(userId)
                .messageType("chat")
                .timestamp(Instant.now())
                .build();
    }

    /**
     * Create bot message
     */
    public static ChatMessage botMessage(String sessionId, String tenantId, String content) {
        return ChatMessage.builder()
                .messageId(java.util.UUID.randomUUID().toString())
                .sessionId(sessionId)
                .tenantId(tenantId)
                .content(content)
                .senderType("bot")
                .senderId("bot")
                .messageType("chat")
                .timestamp(Instant.now())
                .build();
    }

    /**
     * Create agent message
     */
    public static ChatMessage agentMessage(String sessionId, String tenantId, String agentId, String content) {
        return ChatMessage.builder()
                .messageId(java.util.UUID.randomUUID().toString())
                .sessionId(sessionId)
                .tenantId(tenantId)
                .content(content)
                .senderType("agent")
                .senderId(agentId)
                .messageType("chat")
                .timestamp(Instant.now())
                .build();
    }
}
