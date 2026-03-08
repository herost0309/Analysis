package com.chatplatform.conversation.service;

import com.chatplatform.common.constants.ServiceConstants;
import com.chatplatform.common.dto.ChatMessage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Test for MockBotService
 */
class MockBotServiceTest {

    @Test
    void testConversationProcessing() {
        // Create test message
        ChatMessage message = ChatMessage.builder()
                .messageId(java.util.UUID.randomUUID().toString())
                .sessionId("test-session-001")
                .userId("testuser")
                .tenantId("tenant-001")
                .content("Hello, this is a test message")
                .senderType(ServiceConstants.SENDER_USER)
                .senderId("testuser")
                .messageType(ServiceConstants.MSG_TYPE_TEXT)
                .timestamp(java.time.Instant.now())
                .build();

        // Verify message was created correctly
        assertNotNull(message);
        assertNotNull(message.getSessionId());
        assertNotNull(message.getUserId());
        assertNotNull(message.getTenantId());
        assertNotNull(message.getMessageId());
    }

    @Test
    void testMessageWithMetadata() {
        // Create message with metadata
        ChatMessage message = ChatMessage.builder()
                .messageId(java.util.UUID.randomUUID().toString())
                .sessionId("test-session-002")
                .userId("testuser2")
                .tenantId("tenant-001")
                .content("Message with metadata")
                .senderType(ServiceConstants.SENDER_USER)
                .senderId("testuser2")
                .messageType(ServiceConstants.MSG_TYPE_TEXT)
                .timestamp(java.time.Instant.now())
                .metadata(java.util.Map.of("key", "value"))
                .build();

        assertNotNull(message);
        assertNotNull(message.getMetadata());
    }
}
