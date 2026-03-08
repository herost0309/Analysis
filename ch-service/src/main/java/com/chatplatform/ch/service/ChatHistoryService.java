package com.chatplatform.ch.service;

import com.chatplatform.ch.document.ChatMessageDocument;
import com.chatplatform.ch.encryption.SensitiveDataEncryptor;
import com.chatplatform.common.constants.ServiceConstants;
import com.chatplatform.common.dto.ChatMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Chat History Service
 * Manages chat message persistence and synchronization
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatHistoryService {

    private final MongoTemplate mongoTemplate;
    private final SensitiveDataEncryptor encryptor;
    private final StringRedisTemplate redisTemplate;

    @Value("${mongodb.collection.chat-message:chat_messages}")
    private String collectionName;

    /**
     * Save chat message
     */
    public void saveChatMessage(ChatMessage message) {
        log.debug("Saving chat message: {}", message.getMessageId());

        // Convert to document
        ChatMessageDocument document = toDocument(message);

        // Encrypt sensitive data
        document = encryptor.encryptSensitiveData(document);

        // Set sync status
        document.setSyncStatus(ServiceConstants.SYNC_STATUS_PENDING);
        document.setCreatedAt(Instant.now());

        // Save to MongoDB with dynamic collection name
        mongoTemplate.save(document, collectionName);

        // Add to sync queue
        redisTemplate.opsForList().rightPush(
                ServiceConstants.REDIS_SYNC_QUEUE,
                document.getMessageId()
        );

        log.info("Chat message saved locally [messageId={}, sessionId={}, collection={}]",
                document.getMessageId(), document.getSessionId(), collectionName);
    }

    /**
     * Get messages for a session
     */
    public List<ChatMessage> getSessionMessages(String sessionId) {
        Query query = new Query(Criteria.where("sessionId").is(sessionId))
                .with(Sort.by(Sort.Direction.ASC, "timestamp"));

        List<ChatMessageDocument> documents = mongoTemplate.find(query,
                ChatMessageDocument.class, collectionName);

        return documents.stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    /**
     * Get messages for a session with pagination
     */
    public Page<ChatMessage> getSessionMessages(String sessionId, int page, int size) {
        Query query = new Query(Criteria.where("sessionId").is(sessionId))
                .with(Sort.by(Sort.Direction.DESC, "timestamp"))
                .skip((long) page * size)
                .limit(size);

        List<ChatMessageDocument> documents = mongoTemplate.find(query,
                ChatMessageDocument.class, collectionName);

        long total = mongoTemplate.count(
                Query.query(Criteria.where("sessionId").is(sessionId)),
                ChatMessageDocument.class,
                collectionName);

        List<ChatMessage> messages = documents.stream()
                .map(this::toDto)
                .collect(Collectors.toList());

        return new PageImpl<>(messages, PageRequest.of(page, size), total);
    }

    /**
     * Get message by ID
     */
    public Optional<ChatMessage> getMessage(String messageId) {
        Query query = new Query(Criteria.where("messageId").is(messageId));
        ChatMessageDocument document = mongoTemplate.findOne(query,
                ChatMessageDocument.class, collectionName);

        return Optional.ofNullable(document).map(this::toDto);
    }

    /**
     * Delete messages for a session
     */
    public void deleteSessionMessages(String sessionId) {
        log.info("Deleting messages for session: {} from collection: {}", sessionId, collectionName);
        Query query = new Query(Criteria.where("sessionId").is(sessionId));
        mongoTemplate.remove(query, ChatMessageDocument.class, collectionName);
    }

    /**
     * Get message count for a session
     */
    public long getMessageCount(String sessionId) {
        Query query = new Query(Criteria.where("sessionId").is(sessionId));
        return mongoTemplate.count(query, ChatMessageDocument.class, collectionName);
    }

    /**
     * Get messages by tenant and time range
     */
    public List<ChatMessage> getMessagesByTimeRange(String tenantId, Instant start, Instant end) {
        Query query = new Query()
                .addCriteria(Criteria.where("tenantId").is(tenantId))
                .addCriteria(Criteria.where("timestamp").gte(start).lte(end))
                .with(Sort.by(Sort.Direction.ASC, "timestamp"));

        List<ChatMessageDocument> documents = mongoTemplate.find(query,
                ChatMessageDocument.class, collectionName);

        return documents.stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    /**
     * Mark messages as synced
     */
    public void markAsSynced(List<String> messageIds) {
        Instant syncedAt = Instant.now();

        messageIds.forEach(messageId -> {
            Query query = new Query(Criteria.where("messageId").is(messageId));
            ChatMessageDocument doc = mongoTemplate.findOne(query,
                    ChatMessageDocument.class, collectionName);

            if (doc != null) {
                doc.setSyncStatus(ServiceConstants.SYNC_STATUS_SYNCED);
                doc.setSyncedAt(syncedAt);
                mongoTemplate.save(doc, collectionName);
            }
        });

        log.info("Marked {} messages as synced in collection: {}", messageIds.size(), collectionName);
    }

    /**
     * Get pending sync messages
     */
    public List<ChatMessageDocument> getPendingSyncMessages() {
        Query query = new Query(Criteria.where("syncStatus").is(ServiceConstants.SYNC_STATUS_PENDING));
        return mongoTemplate.find(query, ChatMessageDocument.class, collectionName);
    }

    /**
     * Convert DTO to Document
     */
    private ChatMessageDocument toDocument(ChatMessage dto) {
        return ChatMessageDocument.builder()
                .id(dto.getMessageId())
                .messageId(dto.getMessageId())
                .sessionId(dto.getSessionId())
                .tenantId(dto.getTenantId())
                .userId(dto.getUserId())
                .content(dto.getContent())
                .senderType(dto.getSenderType())
                .senderId(dto.getSenderId())
                .timestamp(dto.getTimestamp())
                .build();
    }

    /**
     * Convert Document to DTO
     */
    private ChatMessage toDto(ChatMessageDocument doc) {
        String content = doc.getContent();

        // Decrypt sensitive data if present
        if (doc.getSensitiveData() != null && !doc.getSensitiveData().isEmpty()) {
            content = decryptContent(content, doc.getSensitiveData());
        }

        return ChatMessage.builder()
                .messageId(doc.getMessageId())
                .sessionId(doc.getSessionId())
                .tenantId(doc.getTenantId())
                .userId(doc.getUserId())
                .content(content)
                .senderType(doc.getSenderType())
                .senderId(doc.getSenderId())
                .timestamp(doc.getTimestamp())
                .build();
    }

    /**
     * Decrypt content with sensitive data
     */
    private String decryptContent(String content, List<ChatMessageDocument.SensitiveData> sensitiveDataList) {
        String result = content;
        // Note: In production, proper decryption and placeholder replacement should be implemented
        // This is a simplified version
        return result;
    }
}
