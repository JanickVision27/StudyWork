package com.studywork.service;

import com.studywork.dto.response.AdminRegistrationResponse;
import com.studywork.entity.User;
import com.studywork.enums.AccountStatus;
import com.studywork.enums.Role;
import com.studywork.exception.BadRequestException;
import com.studywork.exception.BusinessRuleException;
import com.studywork.exception.DuplicateResourceException;
import com.studywork.exception.ForbiddenException;
import com.studywork.exception.ResourceNotFoundException;
import com.studywork.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** Administrator-only portal registration review operations. */
@Service
public class AdminService {
    private static final int REJECTION_REASON_MAX_LENGTH = 1000;

    private final UserRepository userRepository;
    private final EmailService emailService;
    private final NotificationService notificationService;

    @Autowired
    public AdminService(UserRepository userRepository, EmailService emailService,
                        NotificationService notificationService) {
        this.userRepository = userRepository;
        this.emailService = emailService;
        this.notificationService = notificationService;
    }

    /** Compatibility constructor for focused tests without in-app notifications. */
    public AdminService(UserRepository userRepository, EmailService emailService) {
        this(userRepository, emailService, null);
    }

    /** Lists every student/teacher registration without exposing profile details. */
    @Transactional(readOnly = true)
    public List<AdminRegistrationResponse> listAccounts(String adminEmail) {
        return listAccounts(adminEmail, null);
    }

    /** Lists student/teacher registrations, optionally restricted to one decision state. */
    @Transactional(readOnly = true)
    public List<AdminRegistrationResponse> listAccounts(String adminEmail, AccountStatus status) {
        requireAdministrator(adminEmail);
        return userRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt")).stream()
                .filter(user -> user.getRole() == Role.STUDENT || user.getRole() == Role.TEACHER)
                .filter(user -> status == null || user.getAccountStatus() == status)
                .map(AdminRegistrationResponse::from)
                .toList();
    }

    /**
     * Decides a pending registration. Repeating the exact decision (including
     * its rejection reason) sends no second email; any change is a conflict.
     */
    @Transactional
    public AdminRegistrationResponse reviewAccount(
            String adminEmail, UUID userId, AccountStatus decision, String reason) {
        requireAdministrator(adminEmail);
        if (decision == null || decision == AccountStatus.PENDING) {
            throw new BadRequestException("Administrator decision must be APPROVED or REJECTED");
        }
        User target = userRepository.findByIdForReview(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found"));
        if (target.getRole() != Role.STUDENT && target.getRole() != Role.TEACHER) {
            throw new ForbiddenException("Administrator accounts cannot be reviewed here");
        }

        String normalizedReason = normalizeReason(decision, reason);
        if (target.getAccountStatus() == decision) {
            if (decision == AccountStatus.REJECTED
                    && !normalizedReason.equals(target.getRejectionReason())) {
                throw new DuplicateResourceException(
                        "Registration was already rejected with a different reason");
            }
            return AdminRegistrationResponse.from(target);
        }
        if (target.getAccountStatus() != AccountStatus.PENDING) {
            throw new DuplicateResourceException(
                    "Registration has already been reviewed; conflicting decisions are not allowed");
        }
        if (decision == AccountStatus.APPROVED && !target.isEmailVerified()) {
            throw new BusinessRuleException("The user must verify their email before approval");
        }

        target.setAccountStatus(decision);
        target.setRejectionReason(decision == AccountStatus.REJECTED ? normalizedReason : null);
        User saved = userRepository.saveAndFlush(target);
        if (notificationService != null) {
            notificationService.notifyRegistrationDecision(saved, decision, saved.getRejectionReason());
        }
        EmailService.afterCommit(() -> emailService.sendRegistrationDecisionEmail(
                saved.getEmail(), saved.getFullName(), decision, saved.getRejectionReason()));
        return AdminRegistrationResponse.from(saved);
    }

    private String normalizeReason(AccountStatus decision, String reason) {
        String normalized = reason == null ? null : reason.strip();
        if (normalized != null && normalized.length() > REJECTION_REASON_MAX_LENGTH) {
            throw new BadRequestException("Rejection reason must be at most 1000 characters");
        }
        if (decision == AccountStatus.REJECTED
                && (normalized == null || normalized.isBlank())) {
            throw new BadRequestException("Rejection reason is required");
        }
        return normalized;
    }

    private User requireAdministrator(String email) {
        User admin = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (admin.getRole() != Role.ADMIN || !admin.isEmailVerified() || !admin.isApproved()) {
            throw new ForbiddenException("Administrator access required");
        }
        return admin;
    }
}
