package com.chatplatform.common.exception;

/**
 * Authentication Exception
 */
public class AuthenticationException extends BusinessException {

    public AuthenticationException(String message) {
        super(message, "AUTH_ERROR");
    }

    public AuthenticationException(String message, Throwable cause) {
        super(message, "AUTH_ERROR", cause);
    }

    public AuthenticationException(String message, String errorCode) {
        super(message, errorCode);
    }

    public static AuthenticationException invalidToken() {
        return new AuthenticationException("Invalid or expired token");
    }

    public static AuthenticationException unauthorized() {
        return new AuthenticationException("Unauthorized access");
    }

    public static AuthenticationException invalidCredentials() {
        return new AuthenticationException("Invalid username or password");
    }
}
