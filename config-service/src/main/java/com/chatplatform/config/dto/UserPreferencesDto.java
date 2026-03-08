package com.chatplatform.config.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * User Preferences DTO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class UserPreferencesDto {

    private String userId;
    private String tenantId;
    private String theme;
    private String language;
    private NotificationSettingsDto notifications;
    private Map<String, Object> customPreferences;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NotificationSettingsDto {
        private Boolean email;
        private Boolean push;
        private Boolean sound;
    }
}
