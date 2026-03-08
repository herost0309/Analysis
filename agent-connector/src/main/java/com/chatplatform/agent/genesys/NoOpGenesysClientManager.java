package com.chatplatform.agent.genesys;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;

/**
 * No-Op Genesys Client Manager
 * Fallback implementation when Genesys is not configured
 */
@Slf4j
@Service
@ConditionalOnMissingBean(GenesysClientManager.class)
public class NoOpGenesysClientManager {

    @PostConstruct
    public void initialize() {
        log.info("Genesys client not configured (missing client-id). Running in standalone mode.");
    }

    public String sendMessage(String sessionId, String content) {
        log.warn("Genesys not configured. Message for session {} will not be delivered.", sessionId);
        return java.util.UUID.randomUUID().toString();
    }

    public boolean isConnected() {
        return false;
    }

    public ConnectionStatus getConnectionStatus() {
        return new ConnectionStatus(false, false, 0, null, false);
    }

    public void forceReconnect() {
        log.warn("Genesys not configured. Cannot reconnect.");
    }

    public void registerEventHandler(String sessionId, java.util.function.Consumer<Object> handler) {
        // No-op
    }

    public void unregisterEventHandler(String sessionId) {
        // No-op
    }

    public record ConnectionStatus(
            boolean connected,
            boolean connecting,
            int retryCount,
            String channelId,
            boolean authenticated
    ) {}
}
