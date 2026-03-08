package com.chatplatform.config.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.Map;

/**
 * Tenant Configuration Document
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "tenant_configs")
@CompoundIndex(name = "tenant_region_idx", def = "{'tenantId': 1, 'region': 1}", unique = true)
public class TenantConfig {

    @Id
    private String id;

    @Indexed
    private String tenantId;

    private String region;

    private BotConfig botConfig;

    private Map<String, Boolean> features;

    private Map<String, Object> settings;

    private Instant createdAt;

    private Instant updatedAt;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BotConfig {
        private String defaultProvider;
        private String fallbackProvider;
        private Map<String, ProviderConfig> providers;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProviderConfig {
        private String endpoint;
        private String model;
        private Map<String, Object> options;
    }
}
