package com.chatplatform.ch.controller;

import com.chatplatform.ch.service.ChatHistoryService;
import com.chatplatform.common.dto.ApiResponse;
import com.chatplatform.common.dto.ChatMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for ChatHistoryController
 */
@ExtendWith(MockitoExtension.class)
class ChatHistoryControllerTest {

    @Mock
    private ChatHistoryService chatHistoryService;

    @InjectMocks
    private ChatHistoryController controller;

    private ChatMessage testMessage;

    @BeforeEach
    void setUp() {
        testMessage = ChatMessage.builder()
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

    @Nested
    @DisplayName("getSessionMessages Tests")
    class GetSessionMessagesTests {

        @Test
        @DisplayName("Should return messages for session")
        void shouldReturnMessagesForSession() {
            // Arrange
            String sessionId = "session-123";
            List<ChatMessage> messages = List.of(testMessage);
            when(chatHistoryService.getSessionMessages(sessionId)).thenReturn(messages);

            // Act
            ResponseEntity<ApiResponse<List<ChatMessage>>> response =
                    controller.getSessionMessages(sessionId);

            // Assert
            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertNotNull(response.getBody());
            assertTrue(response.getBody().isSuccess());
            assertEquals(1, response.getBody().getData().size());
            assertEquals("msg-123", response.getBody().getData().get(0).getMessageId());
        }

        @Test
        @DisplayName("Should return empty list for non-existent session")
        void shouldReturnEmptyListForNonExistentSession() {
            // Arrange
            String sessionId = "non-existent";
            when(chatHistoryService.getSessionMessages(sessionId)).thenReturn(Collections.emptyList());

            // Act
            ResponseEntity<ApiResponse<List<ChatMessage>>> response =
                    controller.getSessionMessages(sessionId);

            // Assert
            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertNotNull(response.getBody());
            assertTrue(response.getBody().isSuccess());
            assertTrue(response.getBody().getData().isEmpty());
        }
    }

    @Nested
    @DisplayName("getSessionMessagesPaged Tests")
    class GetSessionMessagesPagedTests {

        @Test
        @DisplayName("Should return paginated messages")
        void shouldReturnPaginatedMessages() {
            // Arrange
            String sessionId = "session-123";
            int page = 0;
            int size = 20;
            Page<ChatMessage> messagePage = new PageImpl<>(
                    List.of(testMessage),
                    PageRequest.of(page, size),
                    1
            );
            when(chatHistoryService.getSessionMessages(sessionId, page, size))
                    .thenReturn(messagePage);

            // Act
            ResponseEntity<ApiResponse<Page<ChatMessage>>> response =
                    controller.getSessionMessagesPaged(sessionId, page, size);

            // Assert
            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertNotNull(response.getBody());
            assertTrue(response.getBody().isSuccess());
            assertEquals(1, response.getBody().getData().getContent().size());
            assertEquals(1L, response.getBody().getData().getTotalElements());
        }

        @Test
        @DisplayName("Should handle custom page size")
        void shouldHandleCustomPageSize() {
            // Arrange
            String sessionId = "session-123";
            int page = 1;
            int size = 50;
            Page<ChatMessage> messagePage = new PageImpl<>(
                    Collections.emptyList(),
                    PageRequest.of(page, size),
                    100
            );
            when(chatHistoryService.getSessionMessages(sessionId, page, size))
                    .thenReturn(messagePage);

            // Act
            ResponseEntity<ApiResponse<Page<ChatMessage>>> response =
                    controller.getSessionMessagesPaged(sessionId, page, size);

            // Assert
            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertEquals(50, response.getBody().getData().getSize());
            assertEquals(100L, response.getBody().getData().getTotalElements());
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
            when(chatHistoryService.getMessage(messageId)).thenReturn(Optional.of(testMessage));

            // Act
            ResponseEntity<ApiResponse<ChatMessage>> response =
                    controller.getMessage(messageId);

            // Assert
            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertNotNull(response.getBody());
            assertTrue(response.getBody().isSuccess());
            assertEquals("msg-123", response.getBody().getData().getMessageId());
        }

        @Test
        @DisplayName("Should return 404 when message not found")
        void shouldReturn404WhenMessageNotFound() {
            // Arrange
            String messageId = "non-existent";
            when(chatHistoryService.getMessage(messageId)).thenReturn(Optional.empty());

            // Act
            ResponseEntity<ApiResponse<ChatMessage>> response =
                    controller.getMessage(messageId);

            // Assert
            assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
            assertNull(response.getBody());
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
            List<ChatMessage> messages = List.of(testMessage);
            when(chatHistoryService.getMessagesByTimeRange(tenantId, start, end))
                    .thenReturn(messages);

            // Act
            ResponseEntity<ApiResponse<List<ChatMessage>>> response =
                    controller.getMessagesByTimeRange(tenantId, start, end);

            // Assert
            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertNotNull(response.getBody());
            assertTrue(response.getBody().isSuccess());
            assertEquals(1, response.getBody().getData().size());
        }

        @Test
        @DisplayName("Should return empty list when no messages in range")
        void shouldReturnEmptyListWhenNoMessagesInRange() {
            // Arrange
            String tenantId = "tenant-123";
            Instant start = Instant.now().minusSeconds(3600);
            Instant end = Instant.now();
            when(chatHistoryService.getMessagesByTimeRange(tenantId, start, end))
                    .thenReturn(Collections.emptyList());

            // Act
            ResponseEntity<ApiResponse<List<ChatMessage>>> response =
                    controller.getMessagesByTimeRange(tenantId, start, end);

            // Assert
            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertTrue(response.getBody().getData().isEmpty());
        }
    }

    @Nested
    @DisplayName("deleteSessionMessages Tests")
    class DeleteSessionMessagesTests {

        @Test
        @DisplayName("Should delete session messages")
        void shouldDeleteSessionMessages() {
            // Arrange
            String sessionId = "session-123";
            String tenantId = "tenant-123";
            doNothing().when(chatHistoryService).deleteSessionMessages(sessionId);

            // Act
            ResponseEntity<ApiResponse<Void>> response =
                    controller.deleteSessionMessages(sessionId, tenantId);

            // Assert
            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertNotNull(response.getBody());
            assertTrue(response.getBody().isSuccess());
            verify(chatHistoryService).deleteSessionMessages(sessionId);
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
            when(chatHistoryService.getMessageCount(sessionId)).thenReturn(5L);

            // Act
            ResponseEntity<ApiResponse<Long>> response =
                    controller.getMessageCount(sessionId);

            // Assert
            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertNotNull(response.getBody());
            assertTrue(response.getBody().isSuccess());
            assertEquals(5L, response.getBody().getData());
        }

        @Test
        @DisplayName("Should return zero for empty session")
        void shouldReturnZeroForEmptySession() {
            // Arrange
            String sessionId = "empty-session";
            when(chatHistoryService.getMessageCount(sessionId)).thenReturn(0L);

            // Act
            ResponseEntity<ApiResponse<Long>> response =
                    controller.getMessageCount(sessionId);

            // Assert
            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertEquals(0L, response.getBody().getData());
        }
    }
}
