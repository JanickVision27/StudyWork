package com.studywork.service;

import com.studywork.entity.User;
import com.studywork.enums.AccountStatus;
import com.studywork.enums.Role;
import com.studywork.exception.BusinessRuleException;
import com.studywork.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Isolated tests for registration-decision alerts; no database or email provider is used. */
@ExtendWith(MockitoExtension.class)
class AdminServiceNotificationTest {
    @Mock private UserRepository userRepository;
    @Mock private EmailService emailService;
    @Mock private NotificationService notificationService;

    private AdminService service;

    @BeforeEach
    void setUp() {
        service = new AdminService(userRepository, emailService, notificationService);
    }

    private User account(Role role, AccountStatus status, boolean verified) {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setFullName(role.name() + " User");
        user.setEmail(role.name().toLowerCase() + "-" + UUID.randomUUID() + "@study.test");
        user.setPassword("not-a-real-password");
        user.setRole(role);
        user.setAccountStatus(status);
        user.setEmailVerified(verified);
        return user;
    }

    private User admin() {
        return account(Role.ADMIN, AccountStatus.APPROVED, true);
    }

    private void stubReview(User admin, User applicant) {
        when(userRepository.findByEmail(admin.getEmail())).thenReturn(Optional.of(admin));
        when(userRepository.findByIdForReview(applicant.getId())).thenReturn(Optional.of(applicant));
        when(userRepository.saveAndFlush(applicant)).thenReturn(applicant);
    }

    @Test
    void approvalCreatesUserAlertAndKeepsDecisionEmail() {
        User admin = admin();
        User applicant = account(Role.STUDENT, AccountStatus.PENDING, true);
        stubReview(admin, applicant);

        service.reviewAccount(admin.getEmail(), applicant.getId(), AccountStatus.APPROVED, null);

        verify(notificationService).notifyRegistrationDecision(applicant, AccountStatus.APPROVED, null);
        verify(emailService).sendRegistrationDecisionEmail(
                applicant.getEmail(), applicant.getFullName(), AccountStatus.APPROVED, null);
    }

    @Test
    void rejectionCreatesUserAlertAndKeepsReasonInDecisionEmail() {
        User admin = admin();
        User applicant = account(Role.TEACHER, AccountStatus.PENDING, true);
        stubReview(admin, applicant);

        service.reviewAccount(admin.getEmail(), applicant.getId(), AccountStatus.REJECTED, "Missing details");

        verify(notificationService).notifyRegistrationDecision(
                applicant, AccountStatus.REJECTED, "Missing details");
        verify(emailService).sendRegistrationDecisionEmail(
                applicant.getEmail(), applicant.getFullName(), AccountStatus.REJECTED, "Missing details");
    }

    @Test
    void repeatedIdenticalDecisionDoesNotDuplicateAlertOrEmail() {
        User admin = admin();
        User applicant = account(Role.STUDENT, AccountStatus.APPROVED, true);
        when(userRepository.findByEmail(admin.getEmail())).thenReturn(Optional.of(admin));
        when(userRepository.findByIdForReview(applicant.getId())).thenReturn(Optional.of(applicant));

        service.reviewAccount(admin.getEmail(), applicant.getId(), AccountStatus.APPROVED, null);

        verifyNoInteractions(notificationService, emailService);
    }

    @Test
    void unverifiedApplicantStillCannotBeApprovedOrNotified() {
        User admin = admin();
        User applicant = account(Role.STUDENT, AccountStatus.PENDING, false);
        when(userRepository.findByEmail(admin.getEmail())).thenReturn(Optional.of(admin));
        when(userRepository.findByIdForReview(applicant.getId())).thenReturn(Optional.of(applicant));

        assertThatThrownBy(() -> service.reviewAccount(
                admin.getEmail(), applicant.getId(), AccountStatus.APPROVED, null))
                .isInstanceOf(BusinessRuleException.class);
        verifyNoInteractions(notificationService, emailService);
    }
}
