package com.chatplatform.conversation.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response from bot provider
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BotResponse {

    private String content;
    private String provider;
    private String model;
    private Long processingTimeMs;
    private boolean needsAgentTransfer;
    private String transferReason;
}
