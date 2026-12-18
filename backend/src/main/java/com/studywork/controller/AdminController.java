package com.studywork.controller;

import com.studywork.dto.request.ReviewAccountRequest;
import com.studywork.dto.response.AdminRegistrationResponse;
import com.studywork.dto.response.ApiResponse;
import com.studywork.enums.AccountStatus;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Global administrator endpoints for portal registration review. */
@Tag(name = "Administration")
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {
    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @Operation(summary = "List registrations for review", description = "ADMIN only. Returns only review fields; optional status filters PENDING, APPROVED, or REJECTED.")
    @GetMapping("/users")
    public ResponseEntity<ApiResponse<List<AdminRegistrationResponse>>> listAccounts(
            @AuthenticationPrincipal UserDetails principal,
            @RequestParam(required = false) AccountStatus status) {
        return ResponseEntity.ok(ApiResponse.success(
                "Accounts retrieved", adminService.listAccounts(principal.getUsername(), status)));
    }

    @Operation(summary = "Approve or reject a registration", description = "ADMIN only. Approval requires a verified email; rejection requires a reason. Repeated identical decisions are idempotent; conflicting decisions return 409.")
    @PatchMapping("/users/{userId}/approval")
    public ResponseEntity<ApiResponse<AdminRegistrationResponse>> reviewAccount(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID userId,
            @Valid @RequestBody ReviewAccountRequest request) {
        AdminRegistrationResponse updated = adminService.reviewAccount(
                principal.getUsername(), userId, request.getStatus(), request.getReason());
        String message = "APPROVED".equals(updated.accountStatus())
                ? "Account approved" : "Account rejected";
        return ResponseEntity.ok(ApiResponse.success(message, updated));
    }
}
