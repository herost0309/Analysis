package com.chatplatform.config.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.Map;

/**
 * User Preferences Document
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "user_preferences")
@CompoundIndex(name = "user_tenant_idx", def = "{'userId': 1, 'tenantId': 1}", unique = true)
public class UserPreferences {

    @Id
    private String id;

    private String userId;

    private String tenantId;

    private String theme;

    private String language;

    private NotificationSettings notifications;

    private Map<String, Object> customPreferences;

    private Instant createdAt;

    private Instant updatedAt;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NotificationSettings {
        private Boolean email;
        private Boolean push;
        private Boolean sound;
    }
}
