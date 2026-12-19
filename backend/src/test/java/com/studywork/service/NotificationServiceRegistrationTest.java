package com.studywork.service;

import com.studywork.entity.Notification;
import com.studywork.entity.User;
import com.studywork.enums.AccountStatus;
import com.studywork.enums.Role;
import com.studywork.repository.NotificationRepository;
import com.studywork.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

/** Verifies the persisted registration-alert audience, content, and links without a database. */
@ExtendWith(MockitoExtension.class)
class NotificationServiceRegistrationTest {
    @Mock private NotificationRepository notificationRepository;
    @Mock private UserRepository userRepository;

    private NotificationService service;

    @BeforeEach
    void setUp() {
        service = new NotificationService(notificationRepository, userRepository);
    }

    private User user(Role role) {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setFullName(role.name() + " User");
        user.setEmail(role.name().toLowerCase() + "@study.test");
        user.setRole(role);
        user.setAccountStatus(AccountStatus.APPROVED);
        user.setEmailVerified(true);
        return user;
    }

    @Test
    void newRegistrationAlertBelongsToAdminAndOpensAdminPortal() {
        User admin = user(Role.ADMIN);
        User applicant = user(Role.STUDENT);

        service.notifyAdminNewRegistration(admin, applicant);

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(captor.capture());
        Notification alert = captor.getValue();
        assertThat(alert.getUser()).isSameAs(admin);
        assertThat(alert.getType()).isEqualTo("REGISTRATION");
        assertThat(alert.getTitle()).contains("New registration");
        assertThat(alert.getMessage()).contains(applicant.getFullName(), applicant.getEmail());
        assertThat(alert.getLinkUrl()).isEqualTo("/admin");
        assertThat(alert.isRead()).isFalse();
    }

    @Test
    void approvalAlertTellsApplicantTheyCanLogIn() {
        User applicant = user(Role.STUDENT);

        service.notifyRegistrationDecision(applicant, AccountStatus.APPROVED, null);

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(captor.capture());
        Notification alert = captor.getValue();
        assertThat(alert.getUser()).isSameAs(applicant);
        assertThat(alert.getTitle()).isEqualTo("Registration approved");
        assertThat(alert.getMessage()).contains("approved", "log in");
        assertThat(alert.getLinkUrl()).isEqualTo("/login");
    }

    @Test
    void decisionAlertBelongsToApplicantAndIncludesDecision() {
        User applicant = user(Role.STUDENT);

        service.notifyRegistrationDecision(applicant, AccountStatus.REJECTED, "Missing details");

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(captor.capture());
        Notification alert = captor.getValue();
        assertThat(alert.getUser()).isSameAs(applicant);
        assertThat(alert.getType()).isEqualTo("REGISTRATION");
        assertThat(alert.getTitle()).isEqualTo("Registration rejected");
        assertThat(alert.getMessage()).contains("Missing details");
        assertThat(alert.getLinkUrl()).isEqualTo("/login");
    }
}
