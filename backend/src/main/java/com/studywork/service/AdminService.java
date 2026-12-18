package com.studywork.service;

import com.studywork.dto.response.UserResponse;
import com.studywork.entity.User;
import com.studywork.enums.AccountStatus;
import com.studywork.enums.Role;
import com.studywork.exception.BadRequestException;
import com.studywork.exception.BusinessRuleException;
import com.studywork.exception.ForbiddenException;
import com.studywork.exception.ResourceNotFoundException;
import com.studywork.repository.UserRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** Administrator-only portal account review operations. */
@Service
public class AdminService {
    private final UserRepository userRepository;

    public AdminService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /** Lists student and teacher accounts only; administrator accounts are never exposed here. */
    @Transactional(readOnly = true)
    public List<UserResponse> listAccounts(String adminEmail) {
        requireAdministrator(adminEmail);
        return userRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt")).stream()
                .filter(user -> user.getRole() == Role.STUDENT || user.getRole() == Role.TEACHER)
                .map(UserResponse::from)
                .toList();
    }

    /** Approves or rejects a student/teacher. Rejection also revokes existing JWT access. */
    @Transactional
    public UserResponse reviewAccount(String adminEmail, UUID userId, AccountStatus decision) {
        requireAdministrator(adminEmail);
        if (decision == null || decision == AccountStatus.PENDING) {
            throw new BadRequestException("Administrator decision must be APPROVED or REJECTED");
        }
        User target = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found"));
        if (target.getRole() != Role.STUDENT && target.getRole() != Role.TEACHER) {
            throw new ForbiddenException("Administrator accounts cannot be reviewed here");
        }
        if (decision == AccountStatus.APPROVED && !target.isEmailVerified()) {
            throw new BusinessRuleException("The user must verify their email before approval");
        }
        target.setAccountStatus(decision);
        return UserResponse.from(userRepository.save(target));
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
