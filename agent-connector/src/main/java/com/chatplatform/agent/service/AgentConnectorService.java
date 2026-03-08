package com.chatplatform.agent.service;

import com.chatplatform.agent.dto.AgentRequest;
import com.chatplatform.agent.dto.AgentSession;
import com.chatplatform.agent.dto.AgentSessionStatus;
import com.chatplatform.agent.genesys.GenesysClientManager;
import com.chatplatform.common.constants.ServiceConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Agent Connector Service
 * Handles human agent connections and message routing
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentConnectorService {

    private final GenesysConnectionPool connectionPool;
    private final MessageBridgeService messageBridge;
    private final StringRedisTemplate redisTemplate;

    @Autowired(required = false)
    private GenesysClientManager genesysClientManager;

    // Session state storage
    private final Map<String, AgentSessionState> sessionStates = new ConcurrentHashMap<>();

    private static final String AGENT_SESSION_PREFIX = "agent:session:";

    /**
     * Request agent transfer
     */
    public AgentSession requestAgent(AgentRequest request) {
        String sessionId = request.getSessionId();

        log.info("Requesting agent for session: {}", sessionId);

        // Create session state
        AgentSessionState state = new AgentSessionState(
                sessionId,
                request.getUserId(),
                request.getTenantId(),
                ServiceConstants.AGENT_STATUS_QUEUING,
                Instant.now()
        );
        sessionStates.put(sessionId, state);

        // Store in Redis
        storeSessionState(state);

        // Acquire Genesys connection
        GenesysWebSocketClient connection = connectionPool.acquireConnection(sessionId);

        // Link to the client manager if available
        if (genesysClientManager != null) {
            connection.setClientManager(genesysClientManager);
        }

        // Update state to connecting
        state = state.withStatus(ServiceConstants.AGENT_STATUS_CONNECTING);
        storeSessionState(state);

        // Request agent from Genesys
        // In production, this would call Genesys API to request an agent
        // For now, simulate the connection

        // Update state to connected
        state = state.withStatus(ServiceConstants.AGENT_STATUS_CONNECTED);
        storeSessionState(state);

        return AgentSession.builder()
                .userSessionId(sessionId)
                .agentSessionId(java.util.UUID.randomUUID().toString())
                .queueName("default")
                .estimatedWaitSeconds(0)
                .status(ServiceConstants.AGENT_STATUS_CONNECTED)
                .build();
    }

    /**
     * Send message to agent
     */
    public void sendMessageToAgent(String sessionId, String content) {
        // Prefer using the GenesysClientManager if available
        if (genesysClientManager != null && genesysClientManager.isConnected()) {
            genesysClientManager.sendMessage(sessionId, content);
            log.debug("Message sent to agent via ClientManager for session: {}", sessionId);
            return;
        }

        // Fallback to connection pool
        GenesysWebSocketClient connection = connectionPool.getConnection(sessionId);

        if (connection == null || !connection.isConnected()) {
            log.warn("No active connection for session: {}", sessionId);
            return;
        }

        connection.sendMessage(sessionId, content);
        log.debug("Message sent to agent for session: {}", sessionId);
    }

    /**
     * End agent session
     */
    public void endAgentSession(String sessionId) {
        AgentSessionState state = sessionStates.get(sessionId);

        if (state != null) {
            state = state.withStatus(ServiceConstants.AGENT_STATUS_COMPLETED);
            storeSessionState(state);
        }

        connectionPool.releaseConnection(sessionId);
        log.info("Agent session ended: {}", sessionId);
    }

    /**
     * Get session status
     */
    public AgentSessionStatus getSessionStatus(String sessionId) {
        AgentSessionState state = sessionStates.get(sessionId);

        if (state == null) {
            return AgentSessionStatus.builder()
                    .sessionId(sessionId)
                    .status("NOT_FOUND")
                    .build();
        }

        return AgentSessionStatus.builder()
                .sessionId(state.sessionId())
                .status(state.status())
                .agentConnected(ServiceConstants.AGENT_STATUS_CONNECTED.equals(state.status()))
                .connectedAt(state.connectedAt())
                .build();
    }

    /**
     * Check if Genesys client manager is connected
     */
    public boolean isGenesysConnected() {
        return genesysClientManager != null && genesysClientManager.isConnected();
    }

    /**
     * Get Genesys connection status
     */
    public GenesysClientManager.ConnectionStatus getGenesysConnectionStatus() {
        if (genesysClientManager == null) {
            return new GenesysClientManager.ConnectionStatus(false, false, 0, null, false);
        }
        return genesysClientManager.getConnectionStatus();
    }

    /**
     * Force Genesys reconnection
     */
    public void forceGenesysReconnect() {
        if (genesysClientManager != null) {
            log.info("Forcing Genesys reconnection");
            genesysClientManager.forceReconnect();
        }
    }

    /**
     * Store session state in Redis
     */
    private void storeSessionState(AgentSessionState state) {
        String key = AGENT_SESSION_PREFIX + state.sessionId();
        redisTemplate.opsForValue().set(key, state.toJson());
        sessionStates.put(state.sessionId(), state);
    }

    /**
     * Agent Session State (internal)
     */
    private record AgentSessionState(
            String sessionId,
            String userId,
            String tenantId,
            String status,
            Instant connectedAt
    ) {
        AgentSessionState withStatus(String newStatus) {
            return new AgentSessionState(sessionId, userId, tenantId, newStatus, connectedAt);
        }

        String toJson() {
            return String.format(
                    "{\"sessionId\":\"%s\",\"userId\":\"%s\",\"tenantId\":\"%s\",\"status\":\"%s\",\"connectedAt\":\"%s\"}",
                    sessionId, userId, tenantId, status, connectedAt
            );
        }
    }
}
