package com.chatplatform.agent.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Agent Session Status
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentSessionStatus {

    private String sessionId;
    private String status;
    private String agentId;
    private String queueName;
    private Integer queuePosition;
    private Integer estimatedWaitSeconds;
    private boolean agentConnected;
    private Instant createdAt;
    private Instant connectedAt;
}
