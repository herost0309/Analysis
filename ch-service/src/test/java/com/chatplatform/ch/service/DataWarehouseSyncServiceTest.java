package com.chatplatform.ch.service;

import com.chatplatform.ch.document.ChatMessageDocument;
import com.chatplatform.common.constants.ServiceConstants;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.data.redis.core.ListOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for DataWarehouseSyncService
 */
@ExtendWith(MockitoExtension.class)
class DataWarehouseSyncServiceTest {

    @Mock
    private MongoTemplate mongoTemplate;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ListOperations<String, String> listOperations;

    @Mock
    private RestTemplate restTemplate;

    @InjectMocks
    private DataWarehouseSyncService syncService;

    private static final String COLLECTION_NAME = "test_chat_messages";
    private static final String WAREHOUSE_ENDPOINT = "http://test-warehouse:8086/api/v1";

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(syncService, "collectionName", COLLECTION_NAME);
        ReflectionTestUtils.setField(syncService, "warehouseEndpoint", WAREHOUSE_ENDPOINT);
        ReflectionTestUtils.setField(syncService, "batchSize", 100);
        ReflectionTestUtils.setField(syncService, "retryAttempts", 3);
    }

    @Nested
    @DisplayName("syncToDataWarehouse Tests")
    class SyncToDataWarehouseTests {

        @Test
        @DisplayName("Should sync messages successfully")
        void shouldSyncMessagesSuccessfully() {
            // Arrange
            ChatMessageDocument doc = createTestDocument();
            List<String> messageIds = List.of("msg-123");

            when(redisTemplate.opsForList()).thenReturn(listOperations);
            when(listOperations.leftPop(ServiceConstants.REDIS_SYNC_QUEUE))
                    .thenReturn("msg-123")
                    .thenReturn(null);
            when(mongoTemplate.findOne(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(doc);
            when(restTemplate.postForEntity(anyString(), any(), eq(Void.class)))
                    .thenReturn(ResponseEntity.ok().build());

            // Act
            syncService.syncToDataWarehouse();

            // Assert
            verify(mongoTemplate, times(1)).updateFirst(any(Query.class), any(Update.class),
                    eq(ChatMessageDocument.class), eq(COLLECTION_NAME));
            verify(restTemplate).postForEntity(
                    eq(WAREHOUSE_ENDPOINT + "/chat-messages/batch"),
                    any(DataWarehouseSyncService.SyncRequest.class),
                    eq(Void.class)
            );
        }

        @Test
        @DisplayName("Should do nothing when no messages in queue")
        void shouldDoNothingWhenNoMessagesInQueue() {
            // Arrange
            when(redisTemplate.opsForList()).thenReturn(listOperations);
            when(listOperations.leftPop(ServiceConstants.REDIS_SYNC_QUEUE))
                    .thenReturn(null);

            // Act
            syncService.syncToDataWarehouse();

            // Assert
            verify(mongoTemplate, never()).findOne(any(Query.class), any(), anyString());
            verify(restTemplate, never()).postForEntity(anyString(), any(), any(Class.class));
        }

        @Test
        @DisplayName("Should handle message not found in database")
        void shouldHandleMessageNotFoundInDatabase() {
            // Arrange
            when(redisTemplate.opsForList()).thenReturn(listOperations);
            when(listOperations.leftPop(ServiceConstants.REDIS_SYNC_QUEUE))
                    .thenReturn("non-existent")
                    .thenReturn(null);
            when(mongoTemplate.findOne(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(null);

            // Act
            syncService.syncToDataWarehouse();

            // Assert
            verify(restTemplate, never()).postForEntity(anyString(), any(), any(Class.class));
        }

        @Test
        @DisplayName("Should re-queue messages on sync failure")
        void shouldReQueueMessagesOnSyncFailure() {
            // Arrange
            ChatMessageDocument doc = createTestDocument();

            when(redisTemplate.opsForList()).thenReturn(listOperations);
            when(listOperations.leftPop(ServiceConstants.REDIS_SYNC_QUEUE))
                    .thenReturn("msg-123")
                    .thenReturn(null);
            when(mongoTemplate.findOne(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(doc);
            when(restTemplate.postForEntity(anyString(), any(), eq(Void.class)))
                    .thenThrow(new RuntimeException("Connection refused"));

            // Act
            syncService.syncToDataWarehouse();

            // Assert
            verify(listOperations).rightPush(ServiceConstants.REDIS_SYNC_QUEUE, "msg-123");
            verify(mongoTemplate, never()).updateFirst(any(Query.class), any(Update.class),
                    any(Class.class), anyString());
        }

        @Test
        @DisplayName("Should handle multiple messages in batch")
        void shouldHandleMultipleMessagesInBatch() {
            // Arrange
            ChatMessageDocument doc1 = createTestDocument();
            ChatMessageDocument doc2 = createTestDocument();
            doc2.setMessageId("msg-456");

            when(redisTemplate.opsForList()).thenReturn(listOperations);
            when(listOperations.leftPop(ServiceConstants.REDIS_SYNC_QUEUE))
                    .thenReturn("msg-123")
                    .thenReturn("msg-456")
                    .thenReturn(null);
            when(mongoTemplate.findOne(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(doc1)
                    .thenReturn(doc2);
            when(restTemplate.postForEntity(anyString(), any(), eq(Void.class)))
                    .thenReturn(ResponseEntity.ok().build());

            // Act
            syncService.syncToDataWarehouse();

            // Assert
            verify(mongoTemplate, times(2)).updateFirst(any(Query.class), any(Update.class),
                    eq(ChatMessageDocument.class), eq(COLLECTION_NAME));
        }

        @Test
        @DisplayName("Should retry on transient failure")
        void shouldRetryOnTransientFailure() {
            // Arrange
            ChatMessageDocument doc = createTestDocument();

            when(redisTemplate.opsForList()).thenReturn(listOperations);
            when(listOperations.leftPop(ServiceConstants.REDIS_SYNC_QUEUE))
                    .thenReturn("msg-123")
                    .thenReturn(null);
            when(mongoTemplate.findOne(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(doc);
            when(restTemplate.postForEntity(anyString(), any(), eq(Void.class)))
                    .thenThrow(new RuntimeException("Timeout"))
                    .thenReturn(ResponseEntity.ok().build());

            // Act
            syncService.syncToDataWarehouse();

            // Assert
            verify(restTemplate, times(2)).postForEntity(anyString(), any(), eq(Void.class));
        }
    }

    @Nested
    @DisplayName("SyncRequest Tests")
    class SyncRequestTests {

        @Test
        @DisplayName("Should build sync request correctly")
        void shouldBuildSyncRequestCorrectly() {
            // Arrange
            ChatMessageDocument doc = createTestDocument();
            doc.setRegion("us-east-1");

            when(redisTemplate.opsForList()).thenReturn(listOperations);
            when(listOperations.leftPop(ServiceConstants.REDIS_SYNC_QUEUE))
                    .thenReturn("msg-123")
                    .thenReturn(null);
            when(mongoTemplate.findOne(any(Query.class), eq(ChatMessageDocument.class), eq(COLLECTION_NAME)))
                    .thenReturn(doc);

            ArgumentCaptor<DataWarehouseSyncService.SyncRequest> requestCaptor =
                    ArgumentCaptor.forClass(DataWarehouseSyncService.SyncRequest.class);

            when(restTemplate.postForEntity(anyString(), requestCaptor.capture(), eq(Void.class)))
                    .thenReturn(ResponseEntity.ok().build());

            // Act
            syncService.syncToDataWarehouse();

            // Assert
            DataWarehouseSyncService.SyncRequest request = requestCaptor.getValue();
            assertNotNull(request.getMessages());
            assertEquals(1, request.getMessages().size());

            DataWarehouseSyncService.SyncMessage syncMsg = request.getMessages().get(0);
            assertEquals("msg-123", syncMsg.getMessageId());
            assertEquals("session-123", syncMsg.getSessionId());
            assertEquals("tenant-123", syncMsg.getTenantId());
            assertEquals("user-123", syncMsg.getUserId());
            assertEquals("Test content", syncMsg.getContent());
            assertEquals("USER", syncMsg.getSenderType());
            assertEquals("user-123", syncMsg.getSenderId());
            assertEquals("us-east-1", syncMsg.getRegion());
        }
    }

    @Nested
    @DisplayName("SyncMessage Tests")
    class SyncMessageTests {

        @Test
        @DisplayName("Should create sync message with all fields")
        void shouldCreateSyncMessageWithAllFields() {
            // Arrange & Act
            Instant timestamp = Instant.now();
            DataWarehouseSyncService.SyncMessage msg = DataWarehouseSyncService.SyncMessage.builder()
                    .messageId("msg-123")
                    .sessionId("session-123")
                    .tenantId("tenant-123")
                    .userId("user-123")
                    .content("content")
                    .senderType("USER")
                    .senderId("sender-123")
                    .timestamp(timestamp)
                    .region("us-east-1")
                    .build();

            // Assert
            assertEquals("msg-123", msg.getMessageId());
            assertEquals("session-123", msg.getSessionId());
            assertEquals("tenant-123", msg.getTenantId());
            assertEquals("user-123", msg.getUserId());
            assertEquals("content", msg.getContent());
            assertEquals("USER", msg.getSenderType());
            assertEquals("sender-123", msg.getSenderId());
            assertEquals(timestamp, msg.getTimestamp());
            assertEquals("us-east-1", msg.getRegion());
        }

        @Test
        @DisplayName("Should handle null values in sync message")
        void shouldHandleNullValuesInSyncMessage() {
            // Arrange & Act
            DataWarehouseSyncService.SyncMessage msg = DataWarehouseSyncService.SyncMessage.builder()
                    .messageId("msg-123")
                    .build();

            // Assert
            assertEquals("msg-123", msg.getMessageId());
            assertNull(msg.getSessionId());
            assertNull(msg.getRegion());
        }
    }

    // Helper methods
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
                .region("us-east-1")
                .syncStatus(ServiceConstants.SYNC_STATUS_PENDING)
                .build();
    }
}
