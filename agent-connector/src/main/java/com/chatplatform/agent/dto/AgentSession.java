package com.chatplatform.agent.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Agent Session
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentSession {

    private String agentSessionId;
    private String userSessionId;
    private String userId;
    private String tenantId;
    private String queueName;
    private Integer estimatedWaitSeconds;
    private String status;
    private String agentId;
    private Instant createdAt;
    private Instant connectedAt;
}
