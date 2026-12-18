package com.studywork.controller;

import com.studywork.dto.request.LoginRequest;
import com.studywork.dto.request.RegisterRequest;
import com.studywork.dto.request.UpdateProfileRequest;
import com.studywork.dto.request.VerifyOtpRequest;
import com.studywork.dto.request.EmailRequest;
import com.studywork.dto.response.ApiResponse;
import com.studywork.dto.response.AuthResponse;
import com.studywork.dto.response.UserResponse;
import com.studywork.dto.response.RegistrationResponse;
import com.studywork.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


/**
 * Authentication endpoints (STEP 9):
 *
 * <ul>
 *   <li>{@code POST /api/v1/auth/register} — create account → email OTP (no token),</li>
 *   <li>{@code POST /api/v1/auth/verify-otp} — verify email; approved users receive a token,</li>
 *   <li>{@code POST /api/v1/auth/login} — obtain token + user when verified and approved,</li>
 *   <li>{@code POST /api/v1/auth/admin/login} — same stored-account login, ADMIN role required,</li>
 *   <li>{@code GET /api/v1/auth/me} — current user from the JWT principal,</li>
 *   <li>{@code PUT /api/v1/auth/profile} — update name → user DTO.</li>
 * </ul>
 *
 * <p>Register, login, OTP, and password-reset endpoints are public in
 * SecurityConfig; /me and /profile require a valid Bearer token. All responses
 * use the {@link ApiResponse} envelope; the
 * principal is {@link UserDetails} with username = email (see
 * {@code CustomUserDetailsService}).</p>

 *
 * <p><b>Access rules (STEP 20)</b> — enforced by the JWT filter + services:
 * <ul>
 *   <li>Registration, login, OTP, and password-reset POST routes — <b>public</b>.</li>
 *   <li>{@code GET /me}, {@code PUT /profile} — any authenticated user
 *       (valid, non-expired JWT; missing/invalid/expired → 401). No role
 *       restriction; email/password changes are not exposed here.</li>
 * </ul>
 */
@Tag(name = "Authentication")
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @Operation(summary = "Register a new user", description = "Public. STUDENT or TEACHER (with valid invitationCode). Starts email verification; new accounts then require admin approval.")
    @PostMapping("/register")
    public ResponseEntity<ApiResponse<RegistrationResponse>> register(
            @Valid @RequestBody RegisterRequest request) {
        RegistrationResponse data = authService.register(request);
        return ResponseEntity.ok(ApiResponse.success(data.message(), data));
    }

    @PostMapping("/verify-otp")
    public ResponseEntity<ApiResponse<AuthResponse>> verifyOtp(@Valid @RequestBody VerifyOtpRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Email verified", authService.verifyOtp(request)));
    }

    @PostMapping("/resend-otp")
    public ResponseEntity<ApiResponse<String>> resendOtp(@Valid @RequestBody EmailRequest request) {
        authService.resendOtp(request);
        return ResponseEntity.ok(ApiResponse.success("New OTP sent successfully.", "New OTP sent successfully."));
    }

    @Operation(summary = "Forgot password — email a 6-digit reset code", description = "Public. Unknown email → 404; known email → OTP valid 10 minutes.")
    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<java.util.Map<String, String>>> forgotPassword(
            @Valid @RequestBody com.studywork.dto.request.ForgotPasswordRequest request) {
        java.util.Map<String, String> data = authService.forgotPassword(request);
        return ResponseEntity.ok(ApiResponse.success(data.get("message"), data));
    }

    @Operation(summary = "Reset password with the emailed OTP", description = "Public. Validates the 6-digit code + 10-minute expiry, then sets the new BCrypt-hashed password.")
    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<java.util.Map<String, String>>> resetPassword(
            @Valid @RequestBody com.studywork.dto.request.ResetPasswordRequest request) {
        java.util.Map<String, String> data = authService.resetPassword(request);
        return ResponseEntity.ok(ApiResponse.success(data.get("message"), data));
    }

    @Operation(summary = "Log in with email and password", description = "Public. Verified, approved users receive a JWT valid for app.jwt.expiration ms; pending/rejected accounts receive a 403 approval error.")
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request) {
        AuthResponse data = authService.login(request);
        return ResponseEntity.ok(ApiResponse.success("Login successful", data));
    }

    @Operation(summary = "Log in as an administrator", description = "Public credential endpoint. Authenticates the stored account and returns a JWT only for a verified, approved account whose persisted role is ADMIN; other roles receive 403.")
    @PostMapping("/admin/login")
    public ResponseEntity<ApiResponse<AuthResponse>> adminLogin(
            @Valid @RequestBody LoginRequest request) {
        AuthResponse data = authService.adminLogin(request);
        return ResponseEntity.ok(ApiResponse.success("Administrator login successful", data));
    }

    @Operation(summary = "Get the current user", description = "Any authenticated user (valid JWT, any role).")
    @GetMapping("/me")
    public ResponseEntity<ApiResponse<UserResponse>> me(
            @AuthenticationPrincipal UserDetails principal) {
        UserResponse data = authService.getMe(principal.getUsername());
        return ResponseEntity.ok(ApiResponse.success("Profile retrieved", data));
    }

    @Operation(summary = "Update the current user's name", description = "Any authenticated user. Email/password are not changeable here.")
    @PutMapping("/profile")
    public ResponseEntity<ApiResponse<UserResponse>> updateProfile(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody UpdateProfileRequest request) {
        UserResponse data = authService.updateProfile(principal.getUsername(), request);
        return ResponseEntity.ok(ApiResponse.success("Profile updated", data));
    }
}
