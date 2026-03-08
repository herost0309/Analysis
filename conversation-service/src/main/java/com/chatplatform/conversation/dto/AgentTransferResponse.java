package com.chatplatform.conversation.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response from agent transfer request
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentTransferResponse {

    private String agentSessionId;
    private String queueName;
    private Integer estimatedWaitSeconds;
    private String status;
    private String message;
}
