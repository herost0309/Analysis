package com.chatplatform.agent.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * Genesys WebSocket Connection Pool
 * Manages connections to Genesys Cloud for agent communication
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GenesysConnectionPool {

    @Value("${genesys.pool.max-size:50}")
    private int maxPoolSize;

    // Session to connection mapping
    private final Map<String, GenesysWebSocketClient> sessionConnections = new ConcurrentHashMap<>();

    // Available connections pool
    private final BlockingQueue<GenesysWebSocketClient> availableConnections = new LinkedBlockingQueue<>();

    @PostConstruct
    public void initialize() {
        log.info("Initializing Genesys connection pool with max size: {}", maxPoolSize);
    }

    /**
     * Acquire connection for a user session
     */
    public GenesysWebSocketClient acquireConnection(String userSessionId) {
        // Check if session already has a connection
        if (sessionConnections.containsKey(userSessionId)) {
            return sessionConnections.get(userSessionId);
        }

        // Try to get from pool
        GenesysWebSocketClient client = availableConnections.poll();
        if (client == null && sessionConnections.size() < maxPoolSize) {
            // Create new connection
            client = createNewConnection();
        } else if (client == null) {
            // Wait for available connection
            try {
                client = availableConnections.take();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("Interrupted while waiting for connection", e);
            }
        }

        // Map session to connection
        sessionConnections.put(userSessionId, client);
        log.info("Acquired Genesys connection for session: {}", userSessionId);
        return client;
    }

    /**
     * Release connection back to pool
     */
    public void releaseConnection(String userSessionId) {
        GenesysWebSocketClient client = sessionConnections.remove(userSessionId);
        if (client != null && client.isConnected()) {
            availableConnections.offer(client);
            log.info("Released Genesys connection for session: {}", userSessionId);
        }
    }

    /**
     * Get connection for session
     */
    public GenesysWebSocketClient getConnection(String userSessionId) {
        return sessionConnections.get(userSessionId);
    }

    /**
     * Send heartbeat to all connections
     */
    @Scheduled(fixedRate = 30000)
    public void heartbeat() {
        log.debug("Sending heartbeat to {} active connections", sessionConnections.size());
        sessionConnections.values().forEach(client -> {
            if (client.isConnected()) {
                client.sendHeartbeat();
            }
        });
    }

    /**
     * Create new Genesys WebSocket connection
     */
    private GenesysWebSocketClient createNewConnection() {
        log.info("Creating new Genesys WebSocket connection");
        return new GenesysWebSocketClient(java.util.UUID.randomUUID().toString());
    }

    /**
     * Cleanup on shutdown
     */
    @PreDestroy
    public void shutdown() {
        log.info("Shutting down Genesys connection pool");
        sessionConnections.values().forEach(GenesysWebSocketClient::close);
        availableConnections.forEach(GenesysWebSocketClient::close);
        sessionConnections.clear();
        availableConnections.clear();
    }

    /**
     * Get pool statistics
     */
    public PoolStats getStats() {
        return new PoolStats(
                sessionConnections.size(),
                availableConnections.size(),
                maxPoolSize
        );
    }

    public record PoolStats(
            int activeConnections,
            int availableConnections,
            int maxPoolSize
    ) {}
}
