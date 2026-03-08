package com.chatplatform.conversation.service;

import com.chatplatform.common.constants.ServiceConstants;
import com.chatplatform.common.dto.ChatMessage;
import com.chatplatform.common.util.JsonUtils;
import com.chatplatform.conversation.bot.BotRouterService;
import com.chatplatform.conversation.dto.AgentTransferRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Conversation Processing Service
 * Processes incoming chat messages and routes them to appropriate handlers
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConversationProcessingService {

    private final BotRouterService botRouterService;
    private final StringRedisTemplate redisTemplate;
    private final AgentTransferService agentTransferService;
    private final ConversationHistoryService historyService;

    /**
     * Process incoming chat message
     */
    public void processMessage(ChatMessage message) {
        log.info("Processing message: sessionId={}, messageId={}",
                message.getSessionId(), message.getMessageId());

        try {
            // 1. Save message to history
            historyService.addToHistory(message);

            // 2. Determine if transfer to agent is needed
            if (shouldTransferToAgent(message)) {
                handleAgentTransfer(message);
                return;
            }

            // 3. Get conversation history for context
            List<ChatMessage> conversationHistory = historyService.getHistory(message.getSessionId());

            // 4. Route to appropriate bot with context
            ChatMessage botResponse = botRouterService.processMessage(message, conversationHistory);

            // 5. Save bot response
            historyService.addToHistory(botResponse);

            // 5. Publish response to Redis
            publishResponse(botResponse);

        } catch (Exception e) {
            log.error("Error processing message", e);
            handleProcessingError(message, e);
        }
    }

    /**
     * Determine if message should be transferred to human agent
     */
    private boolean shouldTransferToAgent(ChatMessage message) {
        String content = message.getContent().toLowerCase();

        // Check for explicit transfer request
        if (content.contains("转人工") ||
            content.contains("人工客服") ||
            content.contains("connect to agent") ||
            content.contains("human agent")) {
            log.info("User requested agent transfer");
            return true;
        }

        // TODO: Add NLU-based detection logic here
        // This could include sentiment analysis, intent detection, etc.

        return false;
    }

    /**
     * Handle transfer to human agent
     */
    private void handleAgentTransfer(ChatMessage message) {
        log.info("Initiating agent transfer for session: {}", message.getSessionId());

        AgentTransferRequest transferRequest = AgentTransferRequest.builder()
                .sessionId(message.getSessionId())
                .userId(message.getUserId())
                .tenantId(message.getTenantId())
                .reason("User requested agent transfer")
                .priority(1)
                .build();

        // Send system message about transfer
        ChatMessage systemMessage = ChatMessage.builder()
                .messageId(java.util.UUID.randomUUID().toString())
                .sessionId(message.getSessionId())
                .tenantId(message.getTenantId())
                .userId(message.getUserId())
                .content("正在为您转接人工客服，请稍候...")
                .senderType(ServiceConstants.SENDER_SYSTEM)
                .senderId("system")
                .messageType(ServiceConstants.MSG_TYPE_SYSTEM)
                .timestamp(java.time.Instant.now())
                .build();

        publishResponse(systemMessage);

        // Initiate transfer
        agentTransferService.transferToAgent(transferRequest);
    }

    /**
     * Publish response to Redis
     */
    private void publishResponse(ChatMessage response) {
        String responseJson = JsonUtils.toJson(response);
        redisTemplate.convertAndSend(ServiceConstants.CHANNEL_CHAT_RESPONSE, responseJson);

        log.debug("Published response to Redis: {}", response.getMessageId());
    }

    /**
     * Handle processing error
     */
    private void handleProcessingError(ChatMessage originalMessage, Exception error) {
        ChatMessage errorMessage = ChatMessage.builder()
                .messageId(java.util.UUID.randomUUID().toString())
                .sessionId(originalMessage.getSessionId())
                .tenantId(originalMessage.getTenantId())
                .userId(originalMessage.getUserId())
                .content("抱歉，处理您的消息时出现问题。请稍后重试或联系人工客服。")
                .senderType(ServiceConstants.SENDER_SYSTEM)
                .senderId("system")
                .messageType(ServiceConstants.MSG_TYPE_SYSTEM)
                .timestamp(java.time.Instant.now())
                .metadata(java.util.Map.of("error", error.getMessage()))
                .build();

        publishResponse(errorMessage);
    }
}
