package com.chatplatform.agent.persistence;

import com.chatplatform.agent.config.GenesysProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Message Persistence Service
 * Handles saving, retrieving, and managing pending messages in MongoDB
 * Provides reliable message delivery with persistence for offline scenarios
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "genesys.message", name = "persistence-enabled", havingValue = "true", matchIfMissing = true)
public class MessagePersistenceService {

    private final PendingMessageRepository repository;
    private final GenesysProperties properties;

    @PostConstruct
    public void initialize() {
        log.info("MessagePersistenceService initialized with persistence enabled");
    }

    /**
     * Save a new pending message
     *
     * @param sessionId User session ID
     * @param content Message content
     * @return Saved pending message
     */
    public PendingMessage savePending(String sessionId, String content) {
        return savePending(sessionId, UUID.randomUUID().toString(), content, "text");
    }

    /**
     * Save a new pending message with specific message ID
     *
     * @param sessionId User session ID
     * @param messageId Unique message ID
     * @param content Message content
     * @param messageType Message type (text, file, etc.)
     * @return Saved pending message
     */
    public PendingMessage savePending(String sessionId, String messageId, String content, String messageType) {
        PendingMessage message = PendingMessage.builder()
                .sessionId(sessionId)
                .messageId(messageId)
                .content(content)
                .messageType(messageType)
                .status(PendingMessage.MessageStatus.PENDING)
                .retryCount(0)
                .maxRetries(properties.getReconnect().getMaxRetries())
                .createdAt(Instant.now())
                .build();

        PendingMessage saved = repository.save(message);
        log.debug("Saved pending message: messageId={}, sessionId={}", messageId, sessionId);
        return saved;
    }

    /**
     * Get pending message by ID
     */
    public Optional<PendingMessage> getById(String id) {
        return repository.findById(id);
    }

    /**
     * Get pending message by message ID
     */
    public Optional<PendingMessage> getByMessageId(String messageId) {
        return repository.findByMessageId(messageId);
    }

    /**
     * Get all pending messages for a session
     */
    public List<PendingMessage> getPendingBySessionId(String sessionId) {
        return repository.findPendingBySessionId(sessionId);
    }

    /**
     * Get all messages that need to be sent/retried
     */
    public List<PendingMessage> getMessagesForRetry() {
        return repository.findByStatusIn(List.of(
                PendingMessage.MessageStatus.PENDING,
                PendingMessage.MessageStatus.SENT
        ));
    }

    /**
     * Mark message as sent (waiting for acknowledgment)
     */
    public void markAsSent(String messageId) {
        repository.findByMessageId(messageId).ifPresent(message -> {
            message.markAsSent();
            repository.save(message);
            log.debug("Message marked as sent: messageId={}", messageId);
        });
    }

    /**
     * Mark message as delivered (acknowledged)
     */
    public void markAsDelivered(String messageId) {
        repository.findByMessageId(messageId).ifPresent(message -> {
            message.markAsDelivered();
            repository.save(message);
            log.debug("Message marked as delivered: messageId={}", messageId);
        });
    }

    /**
     * Mark message as failed
     */
    public void markAsFailed(String messageId, String error) {
        repository.findByMessageId(messageId).ifPresent(message -> {
            message.markAsFailed(error);
            repository.save(message);
            log.warn("Message marked as failed: messageId={}, error={}", messageId, error);
        });
    }

    /**
     * Increment retry count for a message
     */
    public void incrementRetry(String messageId) {
        repository.findByMessageId(messageId).ifPresent(message -> {
            message.incrementRetry();
            repository.save(message);
            log.debug("Message retry incremented: messageId={}, retryCount={}", messageId, message.getRetryCount());
        });
    }

    /**
     * Update message status
     */
    public void updateStatus(String messageId, PendingMessage.MessageStatus status) {
        repository.findByMessageId(messageId).ifPresent(message -> {
            message.setStatus(status);
            message.setLastAttemptAt(Instant.now());
            repository.save(message);
        });
    }

    /**
     * Delete delivered messages for cleanup
     */
    public void deleteDeliveredMessages(String messageId) {
        repository.findByMessageId(messageId).ifPresent(message -> {
            if (message.getStatus() == PendingMessage.MessageStatus.DELIVERED) {
                repository.delete(message);
                log.debug("Deleted delivered message: messageId={}", messageId);
            }
        });
    }

    /**
     * Delete all messages for a session
     */
    public void deleteBySessionId(String sessionId) {
        repository.deleteBySessionId(sessionId);
        log.info("Deleted all messages for session: sessionId={}", sessionId);
    }

    /**
     * Count pending messages for a session
     */
    public long countPendingBySessionId(String sessionId) {
        return repository.countBySessionIdAndStatus(sessionId, PendingMessage.MessageStatus.PENDING);
    }

    /**
     * Scheduled cleanup of old delivered/failed messages
     * Runs every hour
     */
    @Scheduled(fixedRate = 3600000)
    public void cleanupOldMessages() {
        int maxAgeHours = properties.getMessage().getMaxMessageAgeHours();
        Instant cutoff = Instant.now().minus(maxAgeHours, ChronoUnit.HOURS);

        log.info("Running message cleanup for messages older than {} hours", maxAgeHours);

        // Delete old delivered messages
        repository.deleteByStatusAndDeliveredAtBefore(PendingMessage.MessageStatus.DELIVERED, cutoff);

        // Also clean up old failed messages
        List<PendingMessage> oldFailedMessages = repository.findByStatus(PendingMessage.MessageStatus.FAILED)
                .stream()
                .filter(m -> m.getCreatedAt().isBefore(cutoff))
                .toList();

        if (!oldFailedMessages.isEmpty()) {
            repository.deleteAll(oldFailedMessages);
            log.info("Cleaned up {} old failed messages", oldFailedMessages.size());
        }
    }

    /**
     * Get statistics about pending messages
     */
    public MessageStats getStats() {
        List<PendingMessage> pending = repository.findByStatus(PendingMessage.MessageStatus.PENDING);
        List<PendingMessage> sent = repository.findByStatus(PendingMessage.MessageStatus.SENT);
        List<PendingMessage> failed = repository.findByStatus(PendingMessage.MessageStatus.FAILED);

        return new MessageStats(pending.size(), sent.size(), failed.size());
    }

    public record MessageStats(int pending, int sent, int failed) {
        public int total() {
            return pending + sent + failed;
        }
    }
}
