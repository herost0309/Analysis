package com.chatplatform.ch.service;

import com.chatplatform.ch.document.ChatMessageDocument;
import com.chatplatform.ch.encryption.SensitiveDataEncryptor;
import com.chatplatform.common.constants.ServiceConstants;
import com.chatplatform.common.dto.ChatMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.redis.core.ListOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for ChatHistoryService
 */
@ExtendWith(MockitoExtension.class)
class ChatHistoryServiceTest {

    @Mock
    private MongoTemplate mongoTemplate;

    @Mock
    private SensitiveDataEncryptor encryptor;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ListOperations<String, String> listOperations;

    @InjectMocks
    private ChatHistoryService chatHistoryService;

    private static final String COLLECTION_NAME = "test_chat_messages";

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(chatHistoryService, "collectionName", COLLECTION_NAME);
    }

    @Nested
    @DisplayName("saveChatMessage Tests")
    class SaveChatMessageTests {

        @Test
        @DisplayName("Should save message successfully")
        void shouldSaveMessageSuccessfully() {
            // Arrange
            ChatMessage message = createTestChatMessage();
            ChatMessageDocument document = createTestDocument();

            when(encryptor.encryptSensitiveData(any(ChatMessageDocument.class))).thenReturn(document);
            when(redisTemplate.opsForList()).thenReturn(listOperations);

            // Act
            chatHistoryService.saveChatMessage(message);

            // Assert
            verify(mongoTemplate).save(any(ChatMessageDocument.class), eq(COLLECTION_NAME));
            verify(listOperations).rightPush(eq(ServiceConstants.REDIS_SYNC_QUEUE), eq(message.getMessageId()));
            verify(encryptor).encryptSensitiveData(any(ChatMessageDocument.class));
        }

        @Test
        @DisplayName("Should set sync status to pending")
        void shouldSetSyncStatusToPending() {
            // Arrange
            ChatMessage message = createTestChatMessage();
            ChatMessageDocument document = createTestDocument();

            when(encryptor.encryptSensitiveData(any(ChatMessageDocument.class))).thenReturn(document);
            when(redisTemplate.opsForList()).thenReturn(listOperations);

            ArgumentCaptor<ChatMessageDocument> captor = ArgumentCaptor.forClass(ChatMessageDocument.class);

            // Act
            chatHistoryService.saveChatMessage(message);

            // Assert
            verify(mongoTemplate).save(captor.capture(), eq(COLLECTION_NAME));
            assertEquals(ServiceConstants.SYNC_STATUS_PENDING, captor.getValue().getSyncStatus());
            assertNotNull(captor.getValue().getCreatedAt());
        }
    }

    @Nested
    @DisplayName("getSessionMessages Tests")
    class GetSessionMessagesTests {

        @Test
        @DisplayName("Should return messages for session")
        void shouldReturnMessagesForSession() {
            // Arrange
            String sessionId = "session-123";
            List<ChatMessageDocument> documents = List.of(createTestDocument());

            when(mongoTemplate.find(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(documents);

            // Act
            List<ChatMessage> result = chatHistoryService.getSessionMessages(sessionId);

            // Assert
            assertNotNull(result);
            assertEquals(1, result.size());
            assertEquals("msg-123", result.get(0).getMessageId());
        }

        @Test
        @DisplayName("Should return empty list when no messages found")
        void shouldReturnEmptyListWhenNoMessagesFound() {
            // Arrange
            String sessionId = "non-existent-session";
            when(mongoTemplate.find(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(Collections.emptyList());

            // Act
            List<ChatMessage> result = chatHistoryService.getSessionMessages(sessionId);

            // Assert
            assertNotNull(result);
            assertTrue(result.isEmpty());
        }
    }

    @Nested
    @DisplayName("getSessionMessages with Pagination Tests")
    class GetSessionMessagesPaginationTests {

        @Test
        @DisplayName("Should return paginated messages")
        void shouldReturnPaginatedMessages() {
            // Arrange
            String sessionId = "session-123";
            int page = 0;
            int size = 10;
            List<ChatMessageDocument> documents = List.of(createTestDocument());

            when(mongoTemplate.find(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(documents);
            when(mongoTemplate.count(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(1L);

            // Act
            Page<ChatMessage> result = chatHistoryService.getSessionMessages(sessionId, page, size);

            // Assert
            assertNotNull(result);
            assertEquals(1, result.getContent().size());
            assertEquals(1L, result.getTotalElements());
            assertEquals(0, result.getNumber());
            assertEquals(10, result.getSize());
        }

        @Test
        @DisplayName("Should return empty page when no messages found")
        void shouldReturnEmptyPageWhenNoMessagesFound() {
            // Arrange
            String sessionId = "non-existent-session";
            int page = 0;
            int size = 10;

            when(mongoTemplate.find(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(Collections.emptyList());
            when(mongoTemplate.count(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(0L);

            // Act
            Page<ChatMessage> result = chatHistoryService.getSessionMessages(sessionId, page, size);

            // Assert
            assertNotNull(result);
            assertTrue(result.getContent().isEmpty());
            assertEquals(0L, result.getTotalElements());
        }

        @Test
        @DisplayName("Should handle second page correctly")
        void shouldHandleSecondPageCorrectly() {
            // Arrange
            String sessionId = "session-123";
            int page = 1;
            int size = 10;

            when(mongoTemplate.find(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(Collections.emptyList());
            when(mongoTemplate.count(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(15L);

            // Act
            Page<ChatMessage> result = chatHistoryService.getSessionMessages(sessionId, page, size);

            // Assert
            assertEquals(1, result.getNumber());
            assertEquals(15L, result.getTotalElements());
            assertEquals(2, result.getTotalPages());
        }
    }

    @Nested
    @DisplayName("getMessage Tests")
    class GetMessageTests {

        @Test
        @DisplayName("Should return message when found")
        void shouldReturnMessageWhenFound() {
            // Arrange
            String messageId = "msg-123";
            ChatMessageDocument document = createTestDocument();

            when(mongoTemplate.findOne(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(document);

            // Act
            Optional<ChatMessage> result = chatHistoryService.getMessage(messageId);

            // Assert
            assertTrue(result.isPresent());
            assertEquals(messageId, result.get().getMessageId());
        }

        @Test
        @DisplayName("Should return empty when message not found")
        void shouldReturnEmptyWhenMessageNotFound() {
            // Arrange
            String messageId = "non-existent";

            when(mongoTemplate.findOne(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(null);

            // Act
            Optional<ChatMessage> result = chatHistoryService.getMessage(messageId);

            // Assert
            assertFalse(result.isPresent());
        }
    }

    @Nested
    @DisplayName("deleteSessionMessages Tests")
    class DeleteSessionMessagesTests {

        @Test
        @DisplayName("Should delete messages for session")
        void shouldDeleteMessagesForSession() {
            // Arrange
            String sessionId = "session-123";

            // Act
            chatHistoryService.deleteSessionMessages(sessionId);

            // Assert
            verify(mongoTemplate).remove(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME));
        }
    }

    @Nested
    @DisplayName("getMessageCount Tests")
    class GetMessageCountTests {

        @Test
        @DisplayName("Should return message count")
        void shouldReturnMessageCount() {
            // Arrange
            String sessionId = "session-123";
            when(mongoTemplate.count(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(5L);

            // Act
            long count = chatHistoryService.getMessageCount(sessionId);

            // Assert
            assertEquals(5L, count);
        }

        @Test
        @DisplayName("Should return zero when no messages")
        void shouldReturnZeroWhenNoMessages() {
            // Arrange
            String sessionId = "empty-session";
            when(mongoTemplate.count(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(0L);

            // Act
            long count = chatHistoryService.getMessageCount(sessionId);

            // Assert
            assertEquals(0L, count);
        }
    }

    @Nested
    @DisplayName("getMessagesByTimeRange Tests")
    class GetMessagesByTimeRangeTests {

        @Test
        @DisplayName("Should return messages in time range")
        void shouldReturnMessagesInTimeRange() {
            // Arrange
            String tenantId = "tenant-123";
            Instant start = Instant.now().minusSeconds(3600);
            Instant end = Instant.now();
            List<ChatMessageDocument> documents = List.of(createTestDocument());

            when(mongoTemplate.find(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(documents);

            // Act
            List<ChatMessage> result = chatHistoryService.getMessagesByTimeRange(tenantId, start, end);

            // Assert
            assertNotNull(result);
            assertEquals(1, result.size());
        }

        @Test
        @DisplayName("Should return empty list when no messages in range")
        void shouldReturnEmptyListWhenNoMessagesInRange() {
            // Arrange
            String tenantId = "tenant-123";
            Instant start = Instant.now().minusSeconds(3600);
            Instant end = Instant.now();

            when(mongoTemplate.find(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(Collections.emptyList());

            // Act
            List<ChatMessage> result = chatHistoryService.getMessagesByTimeRange(tenantId, start, end);

            // Assert
            assertNotNull(result);
            assertTrue(result.isEmpty());
        }
    }

    @Nested
    @DisplayName("markAsSynced Tests")
    class MarkAsSyncedTests {

        @Test
        @DisplayName("Should mark messages as synced")
        void shouldMarkMessagesAsSynced() {
            // Arrange
            List<String> messageIds = List.of("msg-123", "msg-456");
            ChatMessageDocument doc1 = createTestDocument();
            ChatMessageDocument doc2 = createTestDocument();
            doc2.setMessageId("msg-456");

            when(mongoTemplate.findOne(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(doc1)
                    .thenReturn(doc2);

            // Act
            chatHistoryService.markAsSynced(messageIds);

            // Assert
            verify(mongoTemplate, times(2)).save(any(ChatMessageDocument.class), eq(COLLECTION_NAME));
            assertEquals(ServiceConstants.SYNC_STATUS_SYNCED, doc1.getSyncStatus());
            assertEquals(ServiceConstants.SYNC_STATUS_SYNCED, doc2.getSyncStatus());
            assertNotNull(doc1.getSyncedAt());
            assertNotNull(doc2.getSyncedAt());
        }

        @Test
        @DisplayName("Should skip when message not found")
        void shouldSkipWhenMessageNotFound() {
            // Arrange
            List<String> messageIds = List.of("non-existent");

            when(mongoTemplate.findOne(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(null);

            // Act
            chatHistoryService.markAsSynced(messageIds);

            // Assert
            verify(mongoTemplate, never()).save(any(ChatMessageDocument.class), anyString());
        }

        @Test
        @DisplayName("Should handle empty message list")
        void shouldHandleEmptyMessageList() {
            // Arrange
            List<String> messageIds = Collections.emptyList();

            // Act
            chatHistoryService.markAsSynced(messageIds);

            // Assert
            verify(mongoTemplate, never()).findOne(any(Query.class), eq(ChatMessageDocument.class), anyString());
        }
    }

    @Nested
    @DisplayName("getPendingSyncMessages Tests")
    class GetPendingSyncMessagesTests {

        @Test
        @DisplayName("Should return pending sync messages")
        void shouldReturnPendingSyncMessages() {
            // Arrange
            List<ChatMessageDocument> documents = List.of(createTestDocument());

            when(mongoTemplate.find(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(documents);

            // Act
            List<ChatMessageDocument> result = chatHistoryService.getPendingSyncMessages();

            // Assert
            assertNotNull(result);
            assertEquals(1, result.size());
        }

        @Test
        @DisplayName("Should return empty list when no pending messages")
        void shouldReturnEmptyListWhenNoPendingMessages() {
            // Arrange
            when(mongoTemplate.find(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(Collections.emptyList());

            // Act
            List<ChatMessageDocument> result = chatHistoryService.getPendingSyncMessages();

            // Assert
            assertNotNull(result);
            assertTrue(result.isEmpty());
        }
    }

    @Nested
    @DisplayName("toDto with SensitiveData Tests")
    class ToDtoWithSensitiveDataTests {

        @Test
        @DisplayName("Should handle message with sensitive data")
        void shouldHandleMessageWithSensitiveData() {
            // Arrange
            ChatMessageDocument document = createTestDocument();
            document.setSensitiveData(List.of(
                    ChatMessageDocument.SensitiveData.builder()
                            .type("phone")
                            .position(0)
                            .length(11)
                            .encrypted("encrypted-value")
                            .build()
            ));

            when(mongoTemplate.findOne(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(document);

            // Act
            Optional<ChatMessage> result = chatHistoryService.getMessage("msg-123");

            // Assert
            assertTrue(result.isPresent());
            assertNotNull(result.get().getContent());
        }

        @Test
        @DisplayName("Should handle message without sensitive data")
        void shouldHandleMessageWithoutSensitiveData() {
            // Arrange
            ChatMessageDocument document = createTestDocument();
            document.setSensitiveData(null);

            when(mongoTemplate.findOne(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(document);

            // Act
            Optional<ChatMessage> result = chatHistoryService.getMessage("msg-123");

            // Assert
            assertTrue(result.isPresent());
            assertEquals("Test content", result.get().getContent());
        }

        @Test
        @DisplayName("Should handle message with empty sensitive data list")
        void shouldHandleMessageWithEmptySensitiveDataList() {
            // Arrange
            ChatMessageDocument document = createTestDocument();
            document.setSensitiveData(Collections.emptyList());

            when(mongoTemplate.findOne(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(document);

            // Act
            Optional<ChatMessage> result = chatHistoryService.getMessage("msg-123");

            // Assert
            assertTrue(result.isPresent());
            assertEquals("Test content", result.get().getContent());
        }
    }

    // Helper methods
    private ChatMessage createTestChatMessage() {
        return ChatMessage.builder()
                .messageId("msg-123")
                .sessionId("session-123")
                .tenantId("tenant-123")
                .userId("user-123")
                .content("Test content")
                .senderType("USER")
                .senderId("user-123")
                .timestamp(Instant.now())
                .build();
    }

    private ChatMessageDocument createTestDocument() {
        return ChatMessageDocument.builder()
                .id("id-123")
                .messageId("msg-123")
                .sessionId("session-123")
                .tenantId("tenant-123")
                .userId("user-123")
                .content("Test content")
                .senderType("USER")
                .senderId("user-123")
                .timestamp(Instant.now())
                .syncStatus(ServiceConstants.SYNC_STATUS_PENDING)
                .build();
    }
}
