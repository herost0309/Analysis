package com.chatplatform.ch.service;

import com.chatplatform.ch.document.ChatMessageDocument;
import com.chatplatform.common.constants.ServiceConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Data Warehouse Sync Service
 * Synchronizes chat messages to central data warehouse
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DataWarehouseSyncService {

    @Value("${data-warehouse.endpoint}")
    private String warehouseEndpoint;

    @Value("${data-warehouse.sync-batch-size:100}")
    private int batchSize;

    @Value("${sync.retry-attempts:3}")
    private int retryAttempts;

    @Value("${mongodb.collection.chat-message:chat_messages}")
    private String collectionName;

    private final MongoTemplate mongoTemplate;
    private final StringRedisTemplate redisTemplate;
    private final RestTemplate restTemplate;

    /**
     * Scheduled sync to data warehouse
     */
    @Scheduled(fixedRateString = "${data-warehouse.sync-interval-ms:60000}")
    public void syncToDataWarehouse() {
        log.debug("Starting scheduled sync to data warehouse");

        // Get message IDs from sync queue
        List<String> messageIds = getMessageIdsFromQueue();

        if (messageIds.isEmpty()) {
            log.debug("No messages to sync");
            return;
        }

        // Fetch documents using MongoTemplate
        List<ChatMessageDocument> messages = new ArrayList<>();
        for (String messageId : messageIds) {
            Query query = new Query(Criteria.where("messageId").is(messageId));
            ChatMessageDocument doc = mongoTemplate.findOne(query,
                    ChatMessageDocument.class, collectionName);
            if (doc != null) {
                messages.add(doc);
            }
        }

        if (messages.isEmpty()) {
            log.debug("No message documents found");
            return;
        }

        log.info("Syncing {} messages to data warehouse from collection: {}",
                messages.size(), collectionName);

        // Sync with retry
        boolean success = syncWithRetry(messages);

        if (success) {
            // Update sync status using MongoTemplate
            Instant syncedAt = Instant.now();
            messages.forEach(msg -> {
                Query query = new Query(Criteria.where("messageId").is(msg.getMessageId()));
                Update update = new Update()
                        .set("syncStatus", ServiceConstants.SYNC_STATUS_SYNCED)
                        .set("syncedAt", syncedAt);
                mongoTemplate.updateFirst(query, update, ChatMessageDocument.class, collectionName);
            });

            log.info("Successfully synced {} messages", messages.size());
        } else {
            // Re-queue failed messages
            messageIds.forEach(id ->
                    redisTemplate.opsForList().rightPush(ServiceConstants.REDIS_SYNC_QUEUE, id));
            log.warn("Failed to sync {} messages, Re-queued.", messages.size());
        }
    }

    /**
     * Get message IDs from Redis queue
     */
    private List<String> getMessageIdsFromQueue() {
        List<String> messageIds = new ArrayList<>();

        for (int i = 0; i < batchSize; i++) {
            String messageId = redisTemplate.opsForList()
                    .leftPop(ServiceConstants.REDIS_SYNC_QUEUE);

            if (messageId == null) {
                break;
            }
            messageIds.add(messageId);
        }

        return messageIds;
    }

    /**
     * Sync with retry logic
     */
    private boolean syncWithRetry(List<ChatMessageDocument> messages) {
        for (int attempt = 1; attempt <= retryAttempts; attempt++) {
            try {
                SyncRequest request = buildSyncRequest(messages);
                restTemplate.postForEntity(
                        warehouseEndpoint + "/chat-messages/batch",
                        request,
                        Void.class
                );
                return true;
            } catch (Exception e) {
                log.error("Sync attempt {} failed: {}", attempt, e.getMessage());
                if (attempt < retryAttempts) {
                    sleep(1000 * attempt);  // Exponential backoff
                }
            }
        }
        return false;
    }

    /**
     * Build sync request
     */
    private SyncRequest buildSyncRequest(List<ChatMessageDocument> messages) {
        List<SyncMessage> syncMessages = messages.stream()
                .map(this::toSyncMessage)
                .toList();

        return SyncRequest.builder()
                .messages(syncMessages)
                .build();
    }

    /**
     * Convert document to sync message
     */
    private SyncMessage toSyncMessage(ChatMessageDocument doc) {
        return SyncMessage.builder()
                .messageId(doc.getMessageId())
                .sessionId(doc.getSessionId())
                .tenantId(doc.getTenantId())
                .userId(doc.getUserId())
                .content(doc.getContent())  // Already encrypted
                .senderType(doc.getSenderType())
                .senderId(doc.getSenderId())
                .timestamp(doc.getTimestamp())
                .region(doc.getRegion())
                .build();
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Sync Request DTO
     */
    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class SyncRequest {
        private List<SyncMessage> messages;
    }

    /**
     * Sync Message DTO
     */
    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class SyncMessage {
        private String messageId;
        private String sessionId;
        private String tenantId;
        private String userId;
        private String content;
        private String senderType;
        private String senderId;
        private Instant timestamp;
        private String region;
    }
}
