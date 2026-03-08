package com.chatplatform.conversation.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Request to transfer conversation to human agent
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentTransferRequest {

    private String sessionId;
    private String userId;
    private String tenantId;
    private String reason;
    private List<String> skills;
    private Integer priority;
    private String conversationSummary;
}
