package com.studywork.exception;

/**
 * Thrown when a requested entity does not exist — mapped to HTTP 404.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }

    public ResourceNotFoundException(String message, Throwable cause) {
        super(message, cause);
    }

    /** Convenience factory, e.g. {@code notFound("Classroom", id)}. */
    public static ResourceNotFoundException notFound(String resource, Object id) {
        return new ResourceNotFoundException(resource + " not found: " + id);
    }
}
