package com.chatplatform.conversation.service;

import com.chatplatform.common.dto.ChatMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Mock Bot Service for testing
 * Simulates bot responses without calling actual AI providers
 */
@Service
public class MockBotService {

    @Value("${conversation-service.mock.endpoint:http://localhost:9999/mock}")
    private String mockEndpoint;

    /**
     * Get the mock endpoint
     */
    public String getEndpoint() {
        return mockEndpoint;
    }

    /**
     * Process message and return mock response
     */
    public ChatMessage processMessage(ChatMessage inputMessage, List<ChatMessage> history) {
        return ChatMessage.builder()
                .messageId(java.util.UUID.randomUUID().toString())
                .sessionId(inputMessage.getSessionId())
                .userId(inputMessage.getUserId())
                .tenantId(inputMessage.getTenantId())
                .content("This is a mock response to: " + inputMessage.getContent())
                .senderType("bot")
                .senderId("mock-bot")
                .messageType("text")
                .timestamp(java.time.Instant.now())
                .build();
    }

    /**
     * Check if mock service is available
     */
    public boolean isAvailable() {
        return true;
    }
}
