package com.studywork.exception;

import org.springframework.http.HttpStatus;

/**
 * Upstream Gemini failure (network, timeout, rate limit, invalid key,
 * malformed upstream response). Carries the HTTP status the API should
 * answer with — never exposes upstream bodies or the API key.
 */
public class AiServiceException extends RuntimeException {

    private final HttpStatus status;

    public AiServiceException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }

    public AiServiceException(String message, HttpStatus status, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
