package com.studywork.dto.response;

import com.studywork.entity.User;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Minimum information needed to review a registration. Deliberately separate
 * from UserResponse so profile details and credential-related fields are never
 * exposed by the administration API.
 */
public record AdminRegistrationResponse(
        UUID id,
        String name,
        String email,
        String role,
        boolean emailVerified,
        String accountStatus,
        LocalDateTime createdAt,
        String rejectionReason) {

    public static AdminRegistrationResponse from(User user) {
        return new AdminRegistrationResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole() == null ? null : user.getRole().name(),
                user.isEmailVerified(),
                user.getAccountStatus() == null ? null : user.getAccountStatus().name(),
                user.getCreatedAt(),
                user.getRejectionReason());
    }
}
