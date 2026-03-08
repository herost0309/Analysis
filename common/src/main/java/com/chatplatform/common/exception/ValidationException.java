package com.chatplatform.common.exception;

import java.util.List;

/**
 * Validation Exception
 */
public class ValidationException extends BusinessException {

    private final List<String> validationErrors;

    public ValidationException(String message) {
        super(message, "VALIDATION_ERROR");
        this.validationErrors = null;
    }

    public ValidationException(String message, List<String> validationErrors) {
        super(message, "VALIDATION_ERROR");
        this.validationErrors = validationErrors;
    }

    public List<String> getValidationErrors() {
        return validationErrors;
    }

    public static ValidationException requiredField(String fieldName) {
        return new ValidationException(String.format("Field '%s' is required", fieldName));
    }

    public static ValidationException invalidFormat(String fieldName) {
        return new ValidationException(String.format("Invalid format for field '%s'", fieldName));
    }
}
