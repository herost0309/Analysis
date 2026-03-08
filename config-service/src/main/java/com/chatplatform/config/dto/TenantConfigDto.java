package com.chatplatform.config.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Tenant Configuration DTO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class TenantConfigDto {

    private String tenantId;

    private String region;

    private BotConfigDto botConfig;

    private Map<String, Boolean> features;

    private Map<String, Object> settings;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BotConfigDto {
        private String defaultProvider;
        private String fallbackProvider;
        private Map<String, ProviderConfigDto> providers;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProviderConfigDto {
        private String endpoint;
        private String model;
        private Map<String, Object> options;
    }
}
