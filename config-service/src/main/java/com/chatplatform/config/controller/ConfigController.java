package com.chatplatform.config.controller;

import com.chatplatform.common.dto.ApiResponse;
import com.chatplatform.config.dto.TenantConfigDto;
import com.chatplatform.config.dto.UserPreferencesDto;
import com.chatplatform.config.service.TenantConfigService;
import com.chatplatform.config.service.UserPreferencesService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Config Controller
 * Provides configuration management endpoints with tenant isolation
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/config")
@RequiredArgsConstructor
public class ConfigController {

    private final UserPreferencesService userPreferencesService;
    private final TenantConfigService tenantConfigService;

    // ==================== User Preferences ====================

    /**
     * Get user preferences
     * Users can only access their own preferences
     */
    @GetMapping("/preferences")
    public ResponseEntity<ApiResponse<UserPreferencesDto>> getUserPreferences(
            @RequestHeader("X-User-ID") String userId,
            @RequestHeader("X-Tenant-ID") String tenantId,
            @RequestHeader(value = "X-User-Roles", required = false) String roles) {

        log.info("Getting preferences for user: {}, tenant: {}", userId, tenantId);

        validateTenantAccess(tenantId, roles);

        UserPreferencesDto preferences = userPreferencesService.getPreferences(userId, tenantId);
        return ResponseEntity.ok(ApiResponse.success(preferences));
    }

    /**
     * Update user preferences
     * Users can only update their own preferences
     */
    @PutMapping("/preferences")
    public ResponseEntity<ApiResponse<UserPreferencesDto>> updateUserPreferences(
            @RequestHeader("X-User-ID") String userId,
            @RequestHeader("X-Tenant-ID") String tenantId,
            @RequestHeader(value = "X-User-Roles", required = false) String roles,
            @Valid @RequestBody UserPreferencesDto request) {

        log.info("Updating preferences for user: {}, tenant: {}", userId, tenantId);

        validateTenantAccess(tenantId, roles);

        // Ensure the request is for the same user
        if (request.getUserId() != null && !request.getUserId().equals(userId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiResponse.error("Cannot modify other user's preferences", "FORBIDDEN"));
        }

        UserPreferencesDto preferences = userPreferencesService.updatePreferences(userId, tenantId, request);
        return ResponseEntity.ok(ApiResponse.success("Preferences updated", preferences));
    }

    // ==================== Tenant Config ====================

    /**
     * Get tenant config
     * Requires tenant membership
     */
    @GetMapping("/tenant")
    public ResponseEntity<ApiResponse<TenantConfigDto>> getTenantConfig(
            @RequestHeader("X-Tenant-ID") String tenantId,
            @RequestHeader(value = "X-User-ID", required = false) String userId,
            @RequestHeader(value = "X-User-Roles", required = false) String roles,
            @RequestHeader(value = "X-Region", defaultValue = "us-east-1") String region) {

        log.info("Getting config for tenant: {}, region: {}", tenantId, region);

        validateTenantAccess(tenantId, roles);

        TenantConfigDto config = tenantConfigService.getTenantConfig(tenantId, region);
        return ResponseEntity.ok(ApiResponse.success(config));
    }

    /**
     * Create tenant config (admin only)
     */
    @PostMapping("/tenant")
    public ResponseEntity<ApiResponse<TenantConfigDto>> createTenantConfig(
            @RequestHeader("X-Tenant-ID") String tenantId,
            @RequestHeader("X-User-Roles") String roles,
            @Valid @RequestBody TenantConfigDto request) {

        log.info("Creating config for tenant: {}", tenantId);

        // Require admin role for creating tenant config
        if (!hasAdminRole(roles)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiResponse.error("Admin access required", "FORBIDDEN"));
        }

        validateTenantAccess(tenantId, roles);

        // Ensure tenant ID matches
        if (request.getTenantId() != null && !request.getTenantId().equals(tenantId)) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Tenant ID mismatch", "TENANT_MISMATCH"));
        }
        request.setTenantId(tenantId);

        TenantConfigDto config = tenantConfigService.saveTenantConfig(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Tenant config created", config));
    }

    /**
     * Update tenant config (admin only)
     */
    @PutMapping("/tenant")
    public ResponseEntity<ApiResponse<TenantConfigDto>> updateTenantConfig(
            @RequestHeader("X-Tenant-ID") String tenantId,
            @RequestHeader("X-User-Roles") String roles,
            @Valid @RequestBody TenantConfigDto request) {

        log.info("Updating config for tenant: {}", tenantId);

        // Require admin role for updating tenant config
        if (!hasAdminRole(roles)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiResponse.error("Admin access required", "FORBIDDEN"));
        }

        validateTenantAccess(tenantId, roles);

        // Ensure tenant ID matches
        request.setTenantId(tenantId);

        TenantConfigDto config = tenantConfigService.saveTenantConfig(request);
        return ResponseEntity.ok(ApiResponse.success("Tenant config updated", config));
    }

    /**
     * Delete tenant config (admin only)
     */
    @DeleteMapping("/tenant")
    public ResponseEntity<ApiResponse<Void>> deleteTenantConfig(
            @RequestHeader("X-Tenant-ID") String tenantId,
            @RequestHeader("X-User-Roles") String roles) {

        log.info("Deleting config for tenant: {}", tenantId);

        // Require admin role for deleting tenant config
        if (!hasAdminRole(roles)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiResponse.error("Admin access required", "FORBIDDEN"));
        }

        validateTenantAccess(tenantId, roles);

        tenantConfigService.deleteTenantConfig(tenantId);
        return ResponseEntity.ok(ApiResponse.success("Tenant config deleted", null));
    }

    // ==================== Merged Config ====================

    /**
     * Get merged config (system + region + tenant + user)
     */
    @GetMapping("/merged")
    public ResponseEntity<ApiResponse<Object>> getMergedConfig(
            @RequestHeader("X-User-ID") String userId,
            @RequestHeader("X-Tenant-ID") String tenantId,
            @RequestHeader(value = "X-User-Roles", required = false) String roles,
            @RequestHeader(value = "X-Region", defaultValue = "us-east-1") String region) {

        log.info("Getting merged config for user: {}, tenant: {}, region: {}",
                userId, tenantId, region);

        validateTenantAccess(tenantId, roles);

        // Get user preferences
        UserPreferencesDto userPrefs = userPreferencesService.getPreferences(userId, tenantId);

        // Get tenant config
        TenantConfigDto tenantConfig = tenantConfigService.getTenantConfig(tenantId, region);

        // Build merged config
        MergedConfig mergedConfig = MergedConfig.builder()
                .userPreferences(userPrefs)
                .tenantConfig(tenantConfig)
                .region(region)
                .build();

        return ResponseEntity.ok(ApiResponse.success(mergedConfig));
    }

    // ==================== Feature Flags ====================

    /**
     * Get feature flags for tenant
     */
    @GetMapping("/features")
    public ResponseEntity<ApiResponse<Object>> getFeatureFlags(
            @RequestHeader("X-Tenant-ID") String tenantId,
            @RequestHeader(value = "X-User-Roles", required = false) String roles) {

        log.info("Getting feature flags for tenant: {}", tenantId);

        validateTenantAccess(tenantId, roles);

        // TODO: Implement feature flag service
        return ResponseEntity.ok(ApiResponse.success(java.util.Map.of(
                "features", java.util.List.of(),
                "tenantId", tenantId
        )));
    }

    // ==================== Helper Methods ====================

    /**
     * Validate that the user has access to the tenant
     */
    private void validateTenantAccess(String tenantId, String roles) {
        if (tenantId == null || tenantId.isEmpty()) {
            throw new SecurityException("Tenant ID is required");
        }

        // If user is a super admin, they have access to all tenants
        if (hasSuperAdminRole(roles)) {
            return;
        }

        // For regular users, tenant validation should be done at the gateway level
        // Here we just ensure tenant ID is present
    }

    /**
     * Check if user has admin role
     */
    private boolean hasAdminRole(String roles) {
        if (roles == null || roles.isEmpty()) {
            return false;
        }
        return roles.contains("ADMIN") || roles.contains("ROLE_ADMIN");
    }

    /**
     * Check if user has super admin role
     */
    private boolean hasSuperAdminRole(String roles) {
        if (roles == null || roles.isEmpty()) {
            return false;
        }
        return roles.contains("SUPER_ADMIN") || roles.contains("ROLE_SUPER_ADMIN");
    }

    /**
     * Exception handler for security exceptions
     */
    @ExceptionHandler(SecurityException.class)
    public ResponseEntity<ApiResponse<Void>> handleSecurityException(SecurityException e) {
        log.warn("Security exception: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiResponse.error(e.getMessage(), "ACCESS_DENIED"));
    }

    /**
     * Merged Config DTO
     */
    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class MergedConfig {
        private UserPreferencesDto userPreferences;
        private TenantConfigDto tenantConfig;
        private String region;
    }
}
