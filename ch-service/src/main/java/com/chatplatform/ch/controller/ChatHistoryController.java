package com.chatplatform.ch.controller;

import com.chatplatform.ch.service.ChatHistoryService;
import com.chatplatform.common.dto.ApiResponse;
import com.chatplatform.common.dto.ChatMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

/**
 * Chat History Controller
 * Provides API endpoints for chat history access
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/history")
@RequiredArgsConstructor
public class ChatHistoryController {

    private final ChatHistoryService chatHistoryService;

    /**
     * Get session messages
     */
    @GetMapping("/session/{sessionId}")
    public ResponseEntity<ApiResponse<List<ChatMessage>>> getSessionMessages(
            @PathVariable String sessionId) {

        log.info("Getting messages for session: {}", sessionId);

        List<ChatMessage> messages = chatHistoryService.getSessionMessages(sessionId);

        return ResponseEntity.ok(ApiResponse.success(messages));
    }

    /**
     * Get session messages with pagination
     */
    @GetMapping("/session/{sessionId}/paged")
    public ResponseEntity<ApiResponse<Page<ChatMessage>>> getSessionMessagesPaged(
            @PathVariable String sessionId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        log.info("Getting paginated messages for session: {}", sessionId);

        Page<ChatMessage> messages = chatHistoryService.getSessionMessages(sessionId, page, size);

        return ResponseEntity.ok(ApiResponse.success(messages));
    }

    /**
     * Get single message
     */
    @GetMapping("/message/{messageId}")
    public ResponseEntity<ApiResponse<ChatMessage>> getMessage(
            @PathVariable String messageId) {

        log.info("Getting message: {}", messageId);

        return chatHistoryService.getMessage(messageId)
                .map(msg -> ResponseEntity.ok(ApiResponse.success(msg)))
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Get messages by time range
     */
    @GetMapping("/tenant/{tenantId}/range")
    public ResponseEntity<ApiResponse<List<ChatMessage>>> getMessagesByTimeRange(
            @PathVariable String tenantId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant end) {

        log.info("Getting messages for tenant {} between {} and {}", tenantId, start, end);

        List<ChatMessage> messages = chatHistoryService.getMessagesByTimeRange(tenantId, start, end);

        return ResponseEntity.ok(ApiResponse.success(messages));
    }

    /**
     * Delete session messages
     */
    @DeleteMapping("/session/{sessionId}")
    public ResponseEntity<ApiResponse<Void>> deleteSessionMessages(
            @PathVariable String sessionId,
            @RequestHeader("X-Tenant-ID") String tenantId) {

        log.info("Deleting messages for session: {}", sessionId);

        chatHistoryService.deleteSessionMessages(sessionId);

        return ResponseEntity.ok(ApiResponse.success("Session messages deleted", null));
    }

    /**
     * Get session message count
     */
    @GetMapping("/session/{sessionId}/count")
    public ResponseEntity<ApiResponse<Long>> getMessageCount(
            @PathVariable String sessionId) {

        long count = chatHistoryService.getMessageCount(sessionId);

        return ResponseEntity.ok(ApiResponse.success(count));
    }
}
