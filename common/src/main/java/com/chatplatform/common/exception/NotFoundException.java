package com.chatplatform.common.exception;

/**
 * Resource Not Found Exception
 */
public class NotFoundException extends BusinessException {

    public NotFoundException(String message) {
        super(message, "NOT_FOUND");
    }

    public NotFoundException(String resource, String id) {
        super(String.format("%s not found with id: %s", resource, id), "NOT_FOUND");
    }

    public static NotFoundException session(String sessionId) {
        return new NotFoundException("Session", sessionId);
    }

    public static NotFoundException user(String userId) {
        return new NotFoundException("User", userId);
    }

    public static NotFoundException tenant(String tenantId) {
        return new NotFoundException("Tenant", tenantId);
    }

    public static NotFoundException config(String configKey) {
        return new NotFoundException("Configuration", configKey);
    }
}
