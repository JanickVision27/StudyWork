package com.studywork.dto.response;

public record RegistrationResponse(
        String message,
        String email,
        boolean requiresVerification,
        boolean requiresApproval) {

    /** Compatibility for callers using the original three-argument constructor. */
    public RegistrationResponse(String message, String email, boolean requiresVerification) {
        this(message, email, requiresVerification, true);
    }

    public String getEmail() {
        return email;
    }

    public boolean isRequiresVerification() {
        return requiresVerification;
    }

    public boolean isRequiresApproval() {
        return requiresApproval;
    }
}
