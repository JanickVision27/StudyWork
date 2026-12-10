package com.studywork.exception;

/**
 * Thrown when a request violates a domain/business rule (e.g. submitting to an
 * archived assignment) — mapped to HTTP 422 (Unprocessable Entity).
 */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }

    public BusinessRuleException(String message, Throwable cause) {
        super(message, cause);
    }
}
