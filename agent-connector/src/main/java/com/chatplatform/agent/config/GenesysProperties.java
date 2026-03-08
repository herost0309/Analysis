package com.chatplatform.agent.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Genesys Configuration Properties
 * Maps configuration from application.yml under "genesys" prefix
 */
@Data
@Component
@ConfigurationProperties(prefix = "genesys")
public class GenesysProperties {

    private ApiConfig api = new ApiConfig();
    private WebSocketConfig websocket = new WebSocketConfig();
    private ReconnectConfig reconnect = new ReconnectConfig();
    private MessageConfig message = new MessageConfig();
    private PoolConfig pool = new PoolConfig();

    @Data
    public static class ApiConfig {
        /**
         * Genesys API base URL
         */
        private String baseUrl = "https://api.mypurecloud.com";

        /**
         * OAuth2 client ID
         */
        private String clientId;

        /**
         * OAuth2 client secret
         */
        private String clientSecret;

        /**
         * Genesys region
         */
        private String region = "us-east-1";
    }

    @Data
    public static class WebSocketConfig {
        /**
         * WebSocket endpoint URL
         */
        private String endpoint = "wss://streaming.mypurecloud.com";

        /**
         * Heartbeat interval in milliseconds
         */
        private long heartbeatInterval = 30000;
    }

    @Data
    public static class ReconnectConfig {
        /**
         * Maximum number of reconnection attempts
         */
        private int maxRetries = 3;

        /**
         * Base delay for exponential backoff in milliseconds
         */
        private long baseDelayMs = 1000;

        /**
         * Maximum delay between reconnection attempts in milliseconds
         */
        private long maxDelayMs = 30000;
    }

    @Data
    public static class MessageConfig {
        /**
         * Enable message persistence to MongoDB
         */
        private boolean persistenceEnabled = true;

        /**
         * Retry sending failed messages
         */
        private boolean retryOnFailure = true;

        /**
         * Maximum message age before cleanup (in hours)
         */
        private int maxMessageAgeHours = 24;
    }

    @Data
    public static class PoolConfig {
        /**
         * Maximum pool size for connections
         */
        private int maxSize = 50;

        /**
         * Idle timeout for connections in milliseconds
         */
        private long idleTimeout = 300000;
    }
}
