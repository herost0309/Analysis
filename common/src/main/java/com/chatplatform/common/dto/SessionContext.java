package com.chatplatform.common.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;

/**
 * Session context for chat sessions
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SessionContext {

    private String sessionId;
    private String tenantId;
    private String userId;
    private String region;
    private String status;
    private Instant createdAt;
    private Instant updatedAt;
    private Object preferences;
    private Map<String, String> metadata;

    /**
     * Create new session context
     */
    public static SessionContext create(String sessionId, String tenantId, String userId, String region) {
        Instant now = Instant.now();
        return SessionContext.builder()
                .sessionId(sessionId)
                .tenantId(tenantId)
                .userId(userId)
                .region(region)
                .status("active")
                .createdAt(now)
                .updatedAt(now)
                .build();
    }
}
