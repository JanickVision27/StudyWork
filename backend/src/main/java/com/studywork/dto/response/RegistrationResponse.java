package com.studywork.dto.response;

public record RegistrationResponse(String message, String email, boolean requiresVerification) {
    public String getEmail() {
        return email;
    }

    public boolean isRequiresVerification() {
        return requiresVerification;
    }
}
