package com.chatplatform.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;

/**
 * Token Validation Response DTO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ValidateTokenResponse {

    private boolean valid;
    private String userId;
    private String tenantId;
    private Instant expiresAt;
    private Map<String, Object> claims;

    public static ValidateTokenResponse valid(String userId, String tenantId,
                                               Instant expiresAt, Map<String, Object> claims) {
        return ValidateTokenResponse.builder()
                .valid(true)
                .userId(userId)
                .tenantId(tenantId)
                .expiresAt(expiresAt)
                .claims(claims)
                .build();
    }

    public static ValidateTokenResponse invalid() {
        return ValidateTokenResponse.builder()
                .valid(false)
                .build();
    }
}
