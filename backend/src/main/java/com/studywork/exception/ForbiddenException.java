package com.studywork.exception;

/**
 * Thrown when an authenticated principal lacks the required role/permission —
 * mapped to HTTP 403.
 */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }

    public ForbiddenException(String message, Throwable cause) {
        super(message, cause);
    }
}
