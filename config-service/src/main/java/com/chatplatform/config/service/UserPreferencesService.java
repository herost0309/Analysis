package com.chatplatform.config.service;

import com.chatplatform.config.dto.UserPreferencesDto;
import com.chatplatform.config.entity.UserPreferences;
import com.chatplatform.config.repository.UserPreferencesRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.HashMap;

/**
 * User Preferences Service
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserPreferencesService {

    private final UserPreferencesRepository repository;

    /**
     * Get user preferences
     */
    public UserPreferencesDto getPreferences(String userId, String tenantId) {
        return repository.findByUserIdAndTenantId(userId, tenantId)
                .map(this::toDto)
                .orElseGet(() -> getDefaultPreferences(userId, tenantId));
    }

    /**
     * Update user preferences
     */
    public UserPreferencesDto updatePreferences(String userId, String tenantId, UserPreferencesDto dto) {
        UserPreferences preferences = repository.findByUserIdAndTenantId(userId, tenantId)
                .orElseGet(() -> createNewPreferences(userId, tenantId));

        // Update fields
        if (dto.getTheme() != null) {
            preferences.setTheme(dto.getTheme());
        }
        if (dto.getLanguage() != null) {
            preferences.setLanguage(dto.getLanguage());
        }
        if (dto.getNotifications() != null) {
            if (preferences.getNotifications() == null) {
                preferences.setNotifications(UserPreferences.NotificationSettings.builder().build());
            }
            if (dto.getNotifications().getEmail() != null) {
                preferences.getNotifications().setEmail(dto.getNotifications().getEmail());
            }
            if (dto.getNotifications().getPush() != null) {
                preferences.getNotifications().setPush(dto.getNotifications().getPush());
            }
            if (dto.getNotifications().getSound() != null) {
                preferences.getNotifications().setSound(dto.getNotifications().getSound());
            }
        }
        if (dto.getCustomPreferences() != null) {
            preferences.setCustomPreferences(dto.getCustomPreferences());
        }

        preferences.setUpdatedAt(Instant.now());

        UserPreferences saved = repository.save(preferences);
        log.info("Updated preferences for user: userId={}, tenantId={}", userId, tenantId);

        return toDto(saved);
    }

    /**
     * Delete user preferences
     */
    public void deletePreferences(String userId, String tenantId) {
        repository.deleteByUserIdAndTenantId(userId, tenantId);
        log.info("Deleted preferences for user: userId={}, tenantId={}", userId, tenantId);
    }

    private UserPreferences createNewPreferences(String userId, String tenantId) {
        Instant now = Instant.now();
        return UserPreferences.builder()
                .userId(userId)
                .tenantId(tenantId)
                .theme("light")
                .language("en-US")
                .notifications(UserPreferences.NotificationSettings.builder()
                        .email(true)
                        .push(true)
                        .sound(true)
                        .build())
                .customPreferences(new HashMap<>())
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    private UserPreferencesDto getDefaultPreferences(String userId, String tenantId) {
        return UserPreferencesDto.builder()
                .userId(userId)
                .tenantId(tenantId)
                .theme("light")
                .language("en-US")
                .notifications(UserPreferencesDto.NotificationSettingsDto.builder()
                        .email(true)
                        .push(true)
                        .sound(true)
                        .build())
                .customPreferences(new HashMap<>())
                .build();
    }

    private UserPreferencesDto toDto(UserPreferences entity) {
        UserPreferencesDto.NotificationSettingsDto notifications = null;
        if (entity.getNotifications() != null) {
            notifications = UserPreferencesDto.NotificationSettingsDto.builder()
                    .email(entity.getNotifications().getEmail())
                    .push(entity.getNotifications().getPush())
                    .sound(entity.getNotifications().getSound())
                    .build();
        }

        return UserPreferencesDto.builder()
                .userId(entity.getUserId())
                .tenantId(entity.getTenantId())
                .theme(entity.getTheme())
                .language(entity.getLanguage())
                .notifications(notifications)
                .customPreferences(entity.getCustomPreferences())
                .build();
    }
}
