package com.studywork.controller;

import com.studywork.dto.request.ReviewAccountRequest;
import com.studywork.dto.response.ApiResponse;
import com.studywork.dto.response.UserResponse;
import com.studywork.service.AdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Global administrator endpoints for portal account approval. */
@Tag(name = "Administration")
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {
    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @Operation(summary = "List student and teacher accounts", description = "ADMIN only. Includes email verification and approval states.")
    @GetMapping("/users")
    public ResponseEntity<ApiResponse<List<UserResponse>>> listAccounts(
            @AuthenticationPrincipal UserDetails principal) {
        return ResponseEntity.ok(ApiResponse.success(
                "Accounts retrieved", adminService.listAccounts(principal.getUsername())));
    }

    @Operation(summary = "Approve or reject an account", description = "ADMIN only. Approval requires a verified email; rejection blocks existing tokens.")
    @PatchMapping("/users/{userId}/approval")
    public ResponseEntity<ApiResponse<UserResponse>> reviewAccount(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID userId,
            @Valid @RequestBody ReviewAccountRequest request) {
        UserResponse updated = adminService.reviewAccount(
                principal.getUsername(), userId, request.getStatus());
        String message = updated.getAccountStatus().equals("APPROVED")
                ? "Account approved" : "Account rejected";
        return ResponseEntity.ok(ApiResponse.success(message, updated));
    }
}
