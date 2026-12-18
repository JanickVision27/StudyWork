package com.studywork.exception;

import com.studywork.dto.response.ApiResponse;
import com.studywork.enums.AccountStatus;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.AuthenticationException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Central exception handling — every error response uses the {@link ApiResponse}
 * envelope with {@code success=false} and a consistent HTTP status code.
 *
 * <p>Status-code contract (kept consistent across all handlers):</p>
 * <ul>
 *   <li>{@link ResourceNotFoundException} → 404</li>
 *   <li>{@link BadRequestException} → 400</li>
 *   <li>{@link BusinessRuleException} → 422</li>
 *   <li>{@link UnauthorizedException} → 401</li>
 *   <li>{@link ForbiddenException} → 403</li>
 *   <li>{@link DuplicateResourceException} → 409</li>
 *   <li>{@link MethodArgumentNotValidException} → 400 with field errors</li>
 *   <li>{@link DataIntegrityViolationException} → 409</li>
 *   <li>{@link JwtException} / {@link AuthenticationException} → 401</li>
 *   <li>any other {@link Exception} → 500 (no stack trace exposed)</li>
 * </ul>
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotFound(ResourceNotFoundException ex) {
        return build(HttpStatus.NOT_FOUND, ex.getMessage(), List.of(ex.getMessage()));
    }

    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<ApiResponse<Void>> handleBadRequest(BadRequestException ex) {
        return build(HttpStatus.BAD_REQUEST, ex.getMessage(), List.of(ex.getMessage()));
    }

    @ExceptionHandler(BusinessRuleException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusinessRule(BusinessRuleException ex) {
        return build(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), List.of(ex.getMessage()));
    }

    @ExceptionHandler(UnauthorizedException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnauthorized(UnauthorizedException ex) {
        return build(HttpStatus.UNAUTHORIZED, ex.getMessage(), List.of(ex.getMessage()));
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<ApiResponse<Void>> handleForbidden(ForbiddenException ex) {
        return build(HttpStatus.FORBIDDEN, ex.getMessage(), List.of(ex.getMessage()));
    }

    @ExceptionHandler(AccountNotApprovedException.class)
    public ResponseEntity<Map<String, Object>> handleAccountNotApproved(AccountNotApprovedException ex) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("error", ex.getMessage());
        body.put("message", ex.getMessage());
        body.put("errors", List.of(ex.getMessage()));
        body.put("requiresApproval", true);
        body.put("accountStatus", ex.getAccountStatus().name());
        body.put("email", ex.getEmail());
        if (ex.getAccountStatus() == AccountStatus.REJECTED
                && ex.getRejectionReason() != null && !ex.getRejectionReason().isBlank()) {
            body.put("rejectionReason", ex.getRejectionReason());
        }
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(body);
    }

    @ExceptionHandler(EmailNotVerifiedException.class)
    public ResponseEntity<Map<String, Object>> handleEmailNotVerified(EmailNotVerifiedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                "success", false,
                "error", "Email not verified",
                "message", "Email not verified",
                "errors", List.of("Email not verified"),
                "requiresVerification", true,
                "email", ex.getEmail()));
    }

    @ExceptionHandler(DuplicateResourceException.class)
    public ResponseEntity<ApiResponse<Void>> handleDuplicate(DuplicateResourceException ex) {
        return build(HttpStatus.CONFLICT, ex.getMessage(), List.of(ex.getMessage()));
    }

    /** Bean Validation failures on request DTOs → 400 with "field: message" entries. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException ex) {
        List<String> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .sorted()
                .collect(Collectors.toList());
        return build(HttpStatus.BAD_REQUEST, "Validation failed", fieldErrors);
    }

    /** Unique-constraint / FK violations surfacing from the database → 409. */
    /**
     * Malformed JSON or an unknown enum value (e.g. {@code priority: "HIGH!!"})
     * must surface as 400, not 500.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotReadable(
            HttpMessageNotReadableException ex) {
        log.warn("Malformed request body: {}", ex.getMessage());
        return build(HttpStatus.BAD_REQUEST, "Malformed request body",
                List.of("Request body is missing, malformed or contains an invalid value"));
    }

    /** Invalid query/path values, including an unknown account-status filter. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex) {
        String parameter = ex.getName() == null ? "request parameter" : ex.getName();
        String message = "Invalid value for " + parameter;
        return build(HttpStatus.BAD_REQUEST, message, List.of(message));
    }

    /**
     * Upstream Gemini failures: rate limit → 429, timeout → 504, everything
     * else (invalid key, network, malformed upstream reply) → 502. The
     * response never contains the API key or upstream payloads.
     */
    @ExceptionHandler(AiServiceException.class)
    public ResponseEntity<ApiResponse<Void>> handleAiService(AiServiceException ex) {
        log.warn("AI service failure ({}): {}", ex.getStatus(), ex.getMessage());
        return build(ex.getStatus(), ex.getMessage(), List.of(ex.getMessage()));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleDataIntegrity(DataIntegrityViolationException ex) {
        String message = "Data integrity violation";
        if (ex.getMessage() != null && !ex.getMessage().isBlank()) {
            message = "Data integrity violation: " + ex.getMessage();
        }
        return build(HttpStatus.CONFLICT, message, List.of(message));
    }

    /** Invalid/expired JWT → 401. */
    @ExceptionHandler(JwtException.class)
    public ResponseEntity<ApiResponse<Void>> handleJwt(JwtException ex) {
        return build(HttpStatus.UNAUTHORIZED, "Invalid or expired token", List.of(ex.getMessage()));
    }

    /** Spring Security authentication failures → 401. */
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiResponse<Void>> handleAuthentication(AuthenticationException ex) {
        return build(HttpStatus.UNAUTHORIZED, "Authentication failed", List.of(ex.getMessage()));
    }

    // The output stream is unusable. Returning an error envelope would fail again.
    @ExceptionHandler(AsyncRequestNotUsableException.class)
    public void handleUnwritableResponse(AsyncRequestNotUsableException failure, HttpServletResponse response) {
        if (failure.getCause() instanceof org.apache.catalina.connector.ClientAbortException) {
            log.debug("Client disconnected during response delivery");
        } else {
            log.warn("Response stream unavailable", failure);
        }
    }

    /**
     * Catch-all → 500 with a generic message; the stack trace is logged server-side
     * only and never exposed to clients.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleGeneric(Exception ex) {
        log.error("Unhandled exception", ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error",
                List.of("An unexpected error occurred"));
    }

    private ResponseEntity<ApiResponse<Void>> build(HttpStatus status, String message,
                                                    List<String> errors) {
        return ResponseEntity.status(status).body(ApiResponse.error(message, errors));
    }
}
