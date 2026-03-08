package com.chatplatform.agent.controller;

import com.chatplatform.agent.dto.AgentRequest;
import com.chatplatform.agent.dto.AgentSession;
import com.chatplatform.agent.dto.AgentSessionStatus;
import com.chatplatform.agent.dto.MessageRequest;
import com.chatplatform.agent.genesys.GenesysClientManager;
import com.chatplatform.agent.persistence.MessagePersistenceService;
import com.chatplatform.agent.service.AgentConnectorService;
import com.chatplatform.agent.service.GenesysConnectionPool;
import com.chatplatform.common.dto.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Agent Connector Controller
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/agent")
@RequiredArgsConstructor
public class AgentConnectorController {

    private final AgentConnectorService agentService;
    private final GenesysConnectionPool connectionPool;

    @Autowired(required = false)
    private GenesysClientManager genesysClientManager;

    @Autowired(required = false)
    private MessagePersistenceService persistenceService;

    /**
     * Request transfer to human agent
     */
    @PostMapping("/request")
    public ResponseEntity<ApiResponse<AgentSession>> requestAgent(
            @Valid @RequestBody AgentRequest request) {

        log.info("Agent transfer request for session: {}", request.getSessionId());

        AgentSession session = agentService.requestAgent(request);

        return ResponseEntity.ok(ApiResponse.success("Agent requested", session));
    }

    /**
     * Send message to agent
     */
    @PostMapping("/message")
    public ResponseEntity<ApiResponse<Void>> sendMessage(
            @Valid @RequestBody MessageRequest request) {

        log.info("Sending message to agent for session: {}", request.getSessionId());

        agentService.sendMessageToAgent(request.getSessionId(), request.getContent());

        return ResponseEntity.ok(ApiResponse.success("Message sent", null));
    }

    /**
     * End agent session
     */
    @DeleteMapping("/session/{sessionId}")
    public ResponseEntity<ApiResponse<Void>> endSession(
            @PathVariable String sessionId) {

        log.info("Ending agent session: {}", sessionId);

        agentService.endAgentSession(sessionId);

        return ResponseEntity.ok(ApiResponse.success("Session ended", null));
    }

    /**
     * Get session status
     */
    @GetMapping("/session/{sessionId}/status")
    public ResponseEntity<ApiResponse<AgentSessionStatus>> getSessionStatus(
            @PathVariable String sessionId) {

        log.info("Getting session status: {}", sessionId);

        AgentSessionStatus status = agentService.getSessionStatus(sessionId);

        return ResponseEntity.ok(ApiResponse.success(status));
    }

    /**
     * Get connection pool statistics
     */
    @GetMapping("/pool/stats")
    public ResponseEntity<ApiResponse<GenesysConnectionPool.PoolStats>> getPoolStats() {
        return ResponseEntity.ok(ApiResponse.success(connectionPool.getStats()));
    }

    /**
     * Get Genesys connection status
     */
    @GetMapping("/genesys/status")
    public ResponseEntity<ApiResponse<GenesysClientManager.ConnectionStatus>> getGenesysStatus() {
        if (genesysClientManager == null) {
            return ResponseEntity.ok(ApiResponse.success(
                    new GenesysClientManager.ConnectionStatus(false, false, 0, null, false)
            ));
        }
        return ResponseEntity.ok(ApiResponse.success(genesysClientManager.getConnectionStatus()));
    }

    /**
     * Force Genesys reconnection
     */
    @PostMapping("/genesys/reconnect")
    public ResponseEntity<ApiResponse<Void>> forceReconnect() {
        if (genesysClientManager == null) {
            return ResponseEntity.ok(ApiResponse.error("Genesys client not configured"));
        }

        genesysClientManager.forceReconnect();
        return ResponseEntity.ok(ApiResponse.success("Reconnection initiated", null));
    }

    /**
     * Get message persistence statistics
     */
    @GetMapping("/messages/stats")
    public ResponseEntity<ApiResponse<MessagePersistenceService.MessageStats>> getMessageStats() {
        if (persistenceService == null) {
            return ResponseEntity.ok(ApiResponse.success(
                    new MessagePersistenceService.MessageStats(0, 0, 0)
            ));
        }
        return ResponseEntity.ok(ApiResponse.success(persistenceService.getStats()));
    }

    /**
     * Get pending messages for a session
     */
    @GetMapping("/session/{sessionId}/pending")
    public ResponseEntity<ApiResponse<Object>> getPendingMessages(@PathVariable String sessionId) {
        if (persistenceService == null) {
            return ResponseEntity.ok(ApiResponse.success(Map.of("enabled", false)));
        }
        return ResponseEntity.ok(ApiResponse.success(Map.of(
                "enabled", true,
                "pending", persistenceService.getPendingBySessionId(sessionId)
        )));
    }
}
