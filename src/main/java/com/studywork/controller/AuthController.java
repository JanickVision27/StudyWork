package com.studywork.controller;

import com.studywork.dto.request.LoginRequest;
import com.studywork.dto.request.RegisterRequest;
import com.studywork.dto.request.UpdateProfileRequest;
import com.studywork.dto.response.ApiResponse;
import com.studywork.dto.response.AuthResponse;
import com.studywork.dto.response.UserResponse;
import com.studywork.service.AuthService;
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
 *   <li>{@code POST /api/v1/auth/register} — create account → token + user,</li>
 *   <li>{@code POST /api/v1/auth/login} — obtain token + user,</li>
 *   <li>{@code GET /api/v1/auth/me} — current user from the JWT principal,</li>
 *   <li>{@code PUT /api/v1/auth/profile} — update name → user DTO.</li>
 * </ul>
 *
 * <p>Register/login are public in SecurityConfig; /me and /profile require a
 * valid Bearer token. All responses use the {@link ApiResponse} envelope; the
 * principal is {@link UserDetails} with username = email (see
 * {@code CustomUserDetailsService}).</p>
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<AuthResponse>> register(
            @Valid @RequestBody RegisterRequest request) {
        AuthResponse data = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Registration successful", data));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request) {
        AuthResponse data = authService.login(request);
        return ResponseEntity.ok(ApiResponse.success("Login successful", data));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<UserResponse>> me(
            @AuthenticationPrincipal UserDetails principal) {
        UserResponse data = authService.getMe(principal.getUsername());
        return ResponseEntity.ok(ApiResponse.success("Profile retrieved", data));
    }

    @PutMapping("/profile")
    public ResponseEntity<ApiResponse<UserResponse>> updateProfile(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody UpdateProfileRequest request) {
        UserResponse data = authService.updateProfile(principal.getUsername(), request);
        return ResponseEntity.ok(ApiResponse.success("Profile updated", data));
    }
}
