package com.studywork.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * POST /api/v1/auth/forgot-password payload.
 *
 * <p>Only the email address is required. An unknown address answers 404
 * ("No account found with this email") — see {@code AuthService#forgotPassword};
 * a known address receives a 6-digit Brevo OTP valid for 10 minutes.</p>
 */
public class ForgotPasswordRequest {

    @NotBlank(message = "Email is required")
    @Email(message = "Email must be valid")
    private String email;

    public ForgotPasswordRequest() {
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }
}
