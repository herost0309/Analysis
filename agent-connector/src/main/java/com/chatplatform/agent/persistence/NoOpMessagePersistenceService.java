package com.chatplatform.agent.persistence;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * No-Op Message Persistence Service
 * Fallback implementation when MongoDB is not configured or persistence is disabled
 */
@Slf4j
@Service
@ConditionalOnMissingBean(MessagePersistenceService.class)
public class NoOpMessagePersistenceService {

    @PostConstruct
    public void initialize() {
        log.info("Message persistence disabled or MongoDB not configured. Running without message persistence.");
    }

    public PendingMessage savePending(String sessionId, String content) {
        return PendingMessage.builder()
                .id(UUID.randomUUID().toString())
                .sessionId(sessionId)
                .messageId(UUID.randomUUID().toString())
                .content(content)
                .status(PendingMessage.MessageStatus.PENDING)
                .createdAt(java.time.Instant.now())
                .build();
    }

    public PendingMessage savePending(String sessionId, String messageId, String content, String messageType) {
        return PendingMessage.builder()
                .id(UUID.randomUUID().toString())
                .sessionId(sessionId)
                .messageId(messageId)
                .content(content)
                .messageType(messageType)
                .status(PendingMessage.MessageStatus.PENDING)
                .createdAt(java.time.Instant.now())
                .build();
    }

    public Optional<PendingMessage> getById(String id) {
        return Optional.empty();
    }

    public Optional<PendingMessage> getByMessageId(String messageId) {
        return Optional.empty();
    }

    public List<PendingMessage> getPendingBySessionId(String sessionId) {
        return Collections.emptyList();
    }

    public List<PendingMessage> getMessagesForRetry() {
        return Collections.emptyList();
    }

    public void markAsSent(String messageId) {
        // No-op
    }

    public void markAsDelivered(String messageId) {
        // No-op
    }

    public void markAsFailed(String messageId, String error) {
        // No-op
    }

    public void incrementRetry(String messageId) {
        // No-op
    }

    public void updateStatus(String messageId, PendingMessage.MessageStatus status) {
        // No-op
    }

    public void deleteDeliveredMessages(String messageId) {
        // No-op
    }

    public void deleteBySessionId(String sessionId) {
        // No-op
    }

    public long countPendingBySessionId(String sessionId) {
        return 0;
    }

    public MessageStats getStats() {
        return new MessageStats(0, 0, 0);
    }

    public record MessageStats(int pending, int sent, int failed) {
        public int total() {
            return 0;
        }
    }
}
