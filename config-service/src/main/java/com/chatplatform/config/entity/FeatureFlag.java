package com.chatplatform.config.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Feature Flag Document
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "feature_flags")
public class FeatureFlag {

    @Id
    private String id;

    @Indexed(unique = true)
    private String flagKey;

    private String description;

    private Boolean defaultValue;

    private FlagConditions conditions;

    private Instant createdAt;

    private Instant updatedAt;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FlagConditions {
        private List<String> regions;
        private List<String> tenants;
        private List<String> users;
        private Map<String, Object> rules;
    }
}
