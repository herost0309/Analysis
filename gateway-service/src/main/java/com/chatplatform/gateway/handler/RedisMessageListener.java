package com.chatplatform.gateway.handler;

import com.chatplatform.common.constants.ServiceConstants;
import com.chatplatform.common.dto.ChatMessage;
import com.chatplatform.common.util.JsonUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

/**
 * Redis Message Listener
 * Receives messages from Redis Pub/Sub and forwards to WebSocket clients
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisMessageListener implements MessageListener {

    private final SimpMessagingTemplate messagingTemplate;

    @Override
    public void onMessage(Message message, byte[] pattern) {
        String channel = new String(message.getChannel());
        String payload = new String(message.getBody());

        log.debug("Received message from Redis channel: {}", channel);

        try {
            if (channel.equals(ServiceConstants.CHANNEL_CHAT_RESPONSE)) {
                handleChatResponse(payload);
            } else if (channel.equals(ServiceConstants.CHANNEL_AGENT_MESSAGES)) {
                handleAgentMessage(payload);
            }
        } catch (Exception e) {
            log.error("Error processing Redis message", e);
        }
    }

    /**
     * Handle chat response from conversation service
     */
    private void handleChatResponse(String payload) {
        ChatMessage message = JsonUtils.fromJson(payload, ChatMessage.class);
        if (message == null || message.getSessionId() == null) {
            log.warn("Invalid chat response message");
            return;
        }

        log.info("Forwarding chat response to session: {}", message.getSessionId());

        // Send to specific conversation topic
        messagingTemplate.convertAndSend(
                "/topic/conversation." + message.getSessionId(),
                message
        );

        // Also send to user queue
        if (message.getUserId() != null) {
            messagingTemplate.convertAndSendToUser(
                    message.getUserId(),
                    "/queue/messages",
                    message
            );
        }
    }

    /**
     * Handle agent message from agent connector
     */
    private void handleAgentMessage(String payload) {
        ChatMessage message = JsonUtils.fromJson(payload, ChatMessage.class);
        if (message == null || message.getSessionId() == null) {
            log.warn("Invalid agent message");
            return;
        }

        log.info("Forwarding agent message to session: {}", message.getSessionId());

        // Send to conversation topic
        messagingTemplate.convertAndSend(
                "/topic/conversation." + message.getSessionId(),
                message
        );

        // Also send to user queue
        if (message.getUserId() != null) {
            messagingTemplate.convertAndSendToUser(
                    message.getUserId(),
                    "/queue/agent",
                    message
            );
        }
    }
}
