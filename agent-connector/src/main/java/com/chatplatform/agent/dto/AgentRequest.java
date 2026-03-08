package com.chatplatform.agent.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Agent Transfer Request
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentRequest {

    @NotBlank(message = "Session ID is required")
    private String sessionId;

    @NotBlank(message = "User ID is required")
    private String userId;

    @NotBlank(message = "Tenant ID is required")
    private String tenantId;

    private String reason;

    private List<String> skills;

    private Integer priority;
}
