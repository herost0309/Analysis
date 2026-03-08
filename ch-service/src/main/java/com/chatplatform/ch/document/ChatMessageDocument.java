package com.chatplatform.ch.document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

/**
 * Chat Message Document for MongoDB
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "chat_messages")
@CompoundIndex(name = "session_timestamp_idx", def = "{'sessionId': 1, 'timestamp': -1}")
@CompoundIndex(name = "tenant_created_idx", def = "{'tenantId': 1, 'createdAt': -1}")
public class ChatMessageDocument {

    @Id
    private String id;

    private String messageId;

    @Indexed
    private String sessionId;

    @Indexed
    private String tenantId;

    @Indexed
    private String userId;

    private String content;  // Encrypted content

    private String senderType;

    private String senderId;

    private String messageType;

    private Instant timestamp;

    private List<SensitiveData> sensitiveData;

    private String syncStatus;

    private Instant syncedAt;

    private Instant createdAt;

    private String region;

    /**
     * Sensitive data marker
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SensitiveData {
        private String type;    // phone, idcard, bankcard, email
        private int position;   // position in content
        private int length;     // original length
        private String encrypted; // encrypted value
    }
}
