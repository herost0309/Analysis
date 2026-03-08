package com.chatplatform.conversation.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Bot Configuration Properties
 */
@Data
@Component
@ConfigurationProperties(prefix = "bot")
public class BotProperties {

    private RoutingConfig routing;
    private Map<String, ProviderConfig> providers;

    @Data
    public static class RoutingConfig {
        /**
         * Default provider to use
         */
        private String defaultProvider;

        /**
         * Fallback provider when default fails
         */
        private String fallbackProvider;

        /**
         * Routing strategy: cost, quality, compliance, round_robin
         */
        private String strategy = "round_robin";
    }

    @Data
    public static class ProviderConfig {
        /**
         * API endpoint URL
         */
        private String endpoint;

        /**
         * API key for authentication
         */
        private String apiKey;

        /**
         * Model identifier
         */
        private String model;

        /**
         * Request timeout in milliseconds
         */
        private Integer timeout = 30000;

        /**
         * System prompt to prepend to conversations
         */
        private String systemPrompt;

        /**
         * Maximum number of history messages to include
         */
        private Integer maxHistoryMessages = 10;

        /**
         * Tags for routing decisions: economy, premium, private, compliant
         */
        private List<String> tags;

        /**
         * Priority (lower = higher priority)
         */
        private Integer priority = 100;

        /**
         * Whether this provider is enabled
         */
        private Boolean enabled = true;
    }
}
