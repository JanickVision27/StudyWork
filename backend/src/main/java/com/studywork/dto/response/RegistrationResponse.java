package com.studywork.dto.response;

public record RegistrationResponse(String message, String email, boolean requiresVerification) {}
