package com.chatplatform.agent.persistence;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * MongoDB Repository for Pending Messages
 * Provides CRUD operations and custom queries for message persistence
 */
@Repository
public interface PendingMessageRepository extends MongoRepository<PendingMessage, String> {

    /**
     * Find all pending messages for a session
     */
    List<PendingMessage> findBySessionId(String sessionId);

    /**
     * Find message by message ID
     */
    Optional<PendingMessage> findByMessageId(String messageId);

    /**
     * Find all messages with a specific status
     */
    List<PendingMessage> findByStatus(PendingMessage.MessageStatus status);

    /**
     * Find all pending messages (status = PENDING)
     */
    default List<PendingMessage> findPendingMessages() {
        return findByStatus(PendingMessage.MessageStatus.PENDING);
    }

    /**
     * Find all pending messages for a session
     */
    default List<PendingMessage> findPendingBySessionId(String sessionId) {
        return findBySessionIdAndStatus(sessionId, PendingMessage.MessageStatus.PENDING);
    }

    /**
     * Find messages by session and status
     */
    List<PendingMessage> findBySessionIdAndStatus(String sessionId, PendingMessage.MessageStatus status);

    /**
     * Find messages that need retry (PENDING or SENT without acknowledgment)
     */
    List<PendingMessage> findByStatusIn(List<PendingMessage.MessageStatus> statuses);

    /**
     * Find messages created before a certain time (for cleanup)
     */
    List<PendingMessage> findByCreatedAtBefore(Instant createdAt);

    /**
     * Find delivered messages older than specified time (for cleanup)
     */
    List<PendingMessage> findByStatusAndDeliveredAtBefore(PendingMessage.MessageStatus status, Instant deliveredAt);

    /**
     * Count pending messages for a session
     */
    long countBySessionIdAndStatus(String sessionId, PendingMessage.MessageStatus status);

    /**
     * Delete all messages for a session
     */
    void deleteBySessionId(String sessionId);

    /**
     * Delete all delivered messages older than specified time
     */
    void deleteByStatusAndDeliveredAtBefore(PendingMessage.MessageStatus status, Instant deliveredAt);
}
