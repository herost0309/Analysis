package com.chatplatform.agent.persistence;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * Pending Message Entity
 * Stores messages that are waiting to be delivered to Genesys
 * Used for reliable message delivery with persistence
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "pending_messages")
public class PendingMessage {

    @Id
    private String id;

    /**
     * User session ID associated with this message
     */
    @Indexed
    private String sessionId;

    /**
     * Genesys conversation ID (if available)
     */
    private String conversationId;

    /**
     * Unique message ID
     */
    @Indexed
    private String messageId;

    /**
     * Message content
     */
    private String content;

    /**
     * Message type (text, file, etc.)
     */
    private String messageType;

    /**
     * Current status of the message
     */
    @Indexed
    private MessageStatus status;

    /**
     * Number of retry attempts
     */
    private int retryCount;

    /**
     * Maximum retry attempts allowed
     */
    private int maxRetries;

    /**
     * Error message if delivery failed
     */
    private String errorMessage;

    /**
     * Timestamp when message was created
     */
    @Indexed
    private Instant createdAt;

    /**
     * Timestamp of last delivery attempt
     */
    private Instant lastAttemptAt;

    /**
     * Timestamp when message was successfully delivered
     */
    private Instant deliveredAt;

    /**
     * Additional metadata as JSON
     */
    private String metadata;

    /**
     * Message status enum
     */
    public enum MessageStatus {
        /**
         * Message is pending delivery
         */
        PENDING,

        /**
         * Message is being sent
         */
        SENDING,

        /**
         * Message sent to Genesys, waiting for acknowledgment
         */
        SENT,

        /**
         * Message acknowledged by Genesys
         */
        DELIVERED,

        /**
         * Message delivery failed after max retries
         */
        FAILED,

        /**
         * Message was cancelled
         */
        CANCELLED
    }

    /**
     * Increment retry count and update last attempt time
     */
    public void incrementRetry() {
        this.retryCount++;
        this.lastAttemptAt = Instant.now();
    }

    /**
     * Check if message can be retried
     */
    public boolean canRetry() {
        return retryCount < maxRetries && status != MessageStatus.DELIVERED && status != MessageStatus.CANCELLED;
    }

    /**
     * Mark message as sent
     */
    public void markAsSent() {
        this.status = MessageStatus.SENT;
        this.lastAttemptAt = Instant.now();
    }

    /**
     * Mark message as delivered
     */
    public void markAsDelivered() {
        this.status = MessageStatus.DELIVERED;
        this.deliveredAt = Instant.now();
    }

    /**
     * Mark message as failed
     */
    public void markAsFailed(String error) {
        this.status = MessageStatus.FAILED;
        this.errorMessage = error;
        this.lastAttemptAt = Instant.now();
    }

    /**
     * Create a new pending message
     */
    public static PendingMessage create(String sessionId, String messageId, String content) {
        return PendingMessage.builder()
                .sessionId(sessionId)
                .messageId(messageId)
                .content(content)
                .messageType("text")
                .status(MessageStatus.PENDING)
                .retryCount(0)
                .maxRetries(3)
                .createdAt(Instant.now())
                .build();
    }
}
