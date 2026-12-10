package com.studywork.dto.response;

import java.util.List;

/**
 * Generic API response envelope used by EVERY endpoint (success and failure).
 *
 * <pre>{@code
 * { "success": boolean, "message": String, "data": T, "errors": List<String> }
 * }</pre>
 *
 * <p>Assumption (documented): on success {@code errors} is {@code null}/empty and
 * {@code data} carries the payload; on failure {@code success=false}, {@code data} is
 * {@code null} and {@code errors} lists human-readable problems (validation errors are
 * formatted as {@code "field: message"}).</p>
 *
 * @param <T> type of the payload
 */
public class ApiResponse<T> {

    private boolean success;
    private String message;
    private T data;
    private List<String> errors;

    public ApiResponse() {
    }

    public ApiResponse(boolean success, String message, T data, List<String> errors) {
        this.success = success;
        this.message = message;
        this.data = data;
        this.errors = errors;
    }

    /** Successful response with a payload. */
    public static <T> ApiResponse<T> success(String message, T data) {
        return new ApiResponse<>(true, message, data, null);
    }

    /** Successful response without a payload. */
    public static <T> ApiResponse<T> success(String message) {
        return new ApiResponse<>(true, message, null, null);
    }

    /** Failed response with a single error. */
    public static <T> ApiResponse<T> error(String message, String error) {
        return new ApiResponse<>(false, message, null, List.of(error));
    }

    /** Failed response with a list of errors. */
    public static <T> ApiResponse<T> error(String message, List<String> errors) {
        return new ApiResponse<>(false, message, null,
                errors == null ? null : List.copyOf(errors));
    }

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public T getData() {
        return data;
    }

    public void setData(T data) {
        this.data = data;
    }

    public List<String> getErrors() {
        return errors;
    }

    public void setErrors(List<String> errors) {
        this.errors = errors;
    }
}
