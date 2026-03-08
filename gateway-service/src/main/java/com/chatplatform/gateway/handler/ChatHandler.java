package com.chatplatform.gateway.handler;

import com.chatplatform.common.constants.ServiceConstants;
import com.chatplatform.common.dto.ChatMessage;
import com.chatplatform.common.dto.SessionContext;
import com.chatplatform.common.util.JsonUtils;
import com.chatplatform.gateway.service.SessionManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;

import java.security.Principal;
import java.time.Instant;
import java.util.Map;

/**
 * Chat WebSocket Handler
 */
@Slf4j
@Controller
@Configuration
@RequiredArgsConstructor
public class ChatHandler {

    private final SessionManager sessionManager;
    private final SimpMessagingTemplate messagingTemplate;
    private final StringRedisTemplate redisTemplate;

    /**
     * Handle incoming chat messages
     */
    @MessageMapping("/chat.sendMessage")
    public void sendMessage(@Payload ChatMessage message, SimpMessageHeaderAccessor headerAccessor) {
        String sessionId = getSessionId(headerAccessor);
        Principal principal = headerAccessor.getUser();

        log.info("Received message from session: {}, user: {}", sessionId, principal != null ? principal.getName() : "anonymous");

        if (sessionId == null) {
            log.warn("No session found for message");
            return;
        }

        SessionContext context = sessionManager.getSession(sessionId);
        if (context == null) {
            log.warn("Session context not found: {}", sessionId);
            return;
        }

        // Enrich message with session info
        message.setMessageId(java.util.UUID.randomUUID().toString());
        message.setSessionId(sessionId);
        message.setTenantId(context.getTenantId());
        message.setUserId(context.getUserId());
        message.setSenderType(ServiceConstants.SENDER_USER);
        message.setSenderId(context.getUserId());
        message.setTimestamp(Instant.now());

        // Publish message to Redis for processing by conversation service
        String messageJson = JsonUtils.toJson(message);
        redisTemplate.convertAndSend(ServiceConstants.CHANNEL_CHAT_MESSAGES, messageJson);

        log.debug("Message published to Redis: {}", message.getMessageId());
    }

    /**
     * Handle typing indicator
     */
    @MessageMapping("/chat.typing")
    public void handleTyping(@Payload Map<String, Object> payload, SimpMessageHeaderAccessor headerAccessor) {
        String sessionId = getSessionId(headerAccessor);

        if (sessionId == null) return;

        SessionContext context = sessionManager.getSession(sessionId);
        if (context == null) return;

        // Send typing indicator to other participants in the conversation
        ChatMessage typingMessage = ChatMessage.builder()
                .sessionId(sessionId)
                .senderType(ServiceConstants.SENDER_USER)
                .senderId(context.getUserId())
                .messageType(ServiceConstants.MSG_TYPE_TYPING)
                .timestamp(Instant.now())
                .metadata(payload)
                .build();

        messagingTemplate.convertAndSend("/topic/conversation." + sessionId + ".typing", typingMessage);
    }

    /**
     * Handle subscription to conversation
     */
    @MessageMapping("/chat.subscribe")
    public void subscribeToConversation(@Payload Map<String, String> payload, SimpMessageHeaderAccessor headerAccessor) {
        String sessionId = getSessionId(headerAccessor);
        String conversationId = payload.get("conversationId");

        log.info("User subscribing to conversation: session={}, conversation={}", sessionId, conversationId);

        // Send confirmation
        messagingTemplate.convertAndSendToUser(
                headerAccessor.getUser().getName(),
                "/queue/subscription",
                Map.of("status", "subscribed", "conversationId", conversationId)
        );
    }

    /**
     * Get session ID from header accessor
     */
    private String getSessionId(SimpMessageHeaderAccessor headerAccessor) {
        Map<String, Object> sessionAttributes = headerAccessor.getSessionAttributes();
        if (sessionAttributes != null) {
            return (String) sessionAttributes.get("sessionId");
        }
        return null;
    }
}
