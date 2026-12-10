package com.studywork.exception;

/**
 * Thrown when a unique constraint would be violated (duplicate email, join code,
 * one submission per assignment, ...) — mapped to HTTP 409.
 */
public class DuplicateResourceException extends RuntimeException {

    public DuplicateResourceException(String message) {
        super(message);
    }

    public DuplicateResourceException(String message, Throwable cause) {
        super(message, cause);
    }
}
