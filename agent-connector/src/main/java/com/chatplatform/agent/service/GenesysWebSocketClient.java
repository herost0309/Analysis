package com.chatplatform.agent.service;

import com.chatplatform.agent.genesys.GenesysClientManager;
import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Genesys WebSocket Client
 * Wrapper around GenesysClientManager for backward compatibility
 * Manages a single WebSocket connection to Genesys Cloud
 */
@Slf4j
public class GenesysWebSocketClient {

    private final String connectionId;
    private final AtomicBoolean connected = new AtomicBoolean(false);
    private Consumer<String> messageHandler;
    private GenesysClientManager clientManager;

    public GenesysWebSocketClient(String connectionId) {
        this.connectionId = connectionId;
    }

    /**
     * Set the GenesysClientManager instance
     */
    public void setClientManager(GenesysClientManager clientManager) {
        this.clientManager = clientManager;
    }

    /**
     * Connect to Genesys WebSocket endpoint
     */
    public void connect(String endpoint, String token) {
        log.info("Connecting to Genesys: endpoint={}, connectionId={}", endpoint, connectionId);

        // If we have a client manager, use it for connection status
        if (clientManager != null) {
            connected.set(clientManager.isConnected());
            log.info("Connection status from client manager: {}", connected.get());
        } else {
            // Fallback to local state (for backward compatibility / testing)
            connected.set(true);
            log.info("Genesys connection established (local mode): {}", connectionId);
        }
    }

    /**
     * Send message through WebSocket
     */
    public void sendMessage(String sessionId, String message) {
        if (!isConnected()) {
            log.warn("Cannot send message - not connected");
            return;
        }

        log.debug("Sending message to Genesys: sessionId={}, message={}", sessionId, message);

        if (clientManager != null) {
            // Use the client manager for reliable message delivery
            clientManager.sendMessage(sessionId, message);
        } else {
            log.warn("No client manager configured, message may not be delivered reliably");
        }
    }

    /**
     * Set message handler for incoming messages
     */
    public void setMessageHandler(Consumer<String> handler) {
        this.messageHandler = handler;
    }

    /**
     * Check if connected
     */
    public boolean isConnected() {
        if (clientManager != null) {
            return clientManager.isConnected();
        }
        return connected.get();
    }

    /**
     * Send heartbeat
     */
    public void sendHeartbeat() {
        if (isConnected()) {
            log.debug("Sending heartbeat for connection: {}", connectionId);
            // Heartbeat is managed by GenesysClientManager
        }
    }

    /**
     * Close connection
     */
    public void close() {
        connected.set(false);
        log.info("Closed Genesys connection: {}", connectionId);
        // Note: We don't disconnect the shared client manager here
        // as it manages connections for multiple sessions
    }

    /**
     * Get connection ID
     */
    public String getConnectionId() {
        return connectionId;
    }

    /**
     * Simulate receiving a message (for testing)
     */
    public void simulateIncomingMessage(String message) {
        if (messageHandler != null) {
            messageHandler.accept(message);
        }
    }
}
