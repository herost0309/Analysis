package com.chatplatform.conversation.service;

import com.chatplatform.conversation.dto.AgentTransferRequest;
import com.chatplatform.conversation.dto.AgentTransferResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

/**
 * Agent Transfer Service
 * Handles transfer to human agents via Agent Connector service
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentTransferService {

    @Value("${agent.connector.url:http://localhost:8085}")
    private String agentConnectorUrl;

    private final RestTemplate restTemplate;

    /**
     * Transfer conversation to human agent
     */
    public AgentTransferResponse transferToAgent(AgentTransferRequest request) {
        log.info("Transferring conversation to agent: sessionId={}", request.getSessionId());

        try {
            String url = agentConnectorUrl + "/api/v1/agent/request";
            ResponseEntity<AgentTransferResponse> response = restTemplate.postForEntity(
                    url,
                    request,
                    AgentTransferResponse.class
            );

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                log.info("Transfer successful: agentSessionId={}", response.getBody().getAgentSessionId());
                return response.getBody();
            }

            log.warn("Transfer failed: {}", response.getStatusCode());
            return null;

        } catch (Exception e) {
            log.error("Failed to transfer to agent", e);
            return null;
        }
    }

    /**
     * End agent session
     */
    public void endAgentSession(String sessionId) {
        log.info("Ending agent session: sessionId={}", sessionId);

        try {
            String url = agentConnectorUrl + "/api/v1/agent/session?sessionId=" + sessionId;
            restTemplate.delete(url);
            log.info("Agent session ended successfully");
        } catch (Exception e) {
            log.error("Failed to end agent session", e);
        }
    }

    /**
     * Get agent session status
     */
    public String getAgentSessionStatus(String sessionId) {
        try {
            String url = agentConnectorUrl + "/api/v1/agent/session/status?sessionId=" + sessionId;
            ResponseEntity<String> response = restTemplate.getForEntity(url, String.class);

            if (response.getStatusCode().is2xxSuccessful()) {
                return response.getBody();
            }
            return null;
        } catch (Exception e) {
            log.error("Failed to get agent session status", e);
            return null;
        }
    }
}
