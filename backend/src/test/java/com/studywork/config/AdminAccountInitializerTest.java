package com.studywork.config;

import com.studywork.entity.User;
import com.studywork.enums.AccountStatus;
import com.studywork.enums.Role;
import com.studywork.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.ApplicationArguments;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Secure environment-only bootstrap administrator provisioning. */
@ExtendWith(MockitoExtension.class)
class AdminAccountInitializerTest {

    @Mock private UserRepository users;
    @Mock private ApplicationArguments arguments;

    private final PasswordEncoder passwords = new BCryptPasswordEncoder();
    private AdminAccountInitializer initializer;

    @BeforeEach
    void setUp() {
        initializer = new AdminAccountInitializer(users, passwords);
        ReflectionTestUtils.setField(initializer, "adminName", "Platform Administrator");
        configure("", "");
    }

    private void configure(String email, String password) {
        ReflectionTestUtils.setField(initializer, "adminEmail", email);
        ReflectionTestUtils.setField(initializer, "adminPassword", password);
    }

    @Test
    void noEnvironmentConfigurationCreatesNoDefaultAdmin() {
        initializer.run(arguments);

        verify(users, never()).findByEmail(anyString());
        verify(users, never()).save(any());
    }

    @Test
    void emailAndPasswordMustBeProvidedTogetherAndPasswordMustBeStrongEnough() {
        configure("admin@example.com", "");
        assertThatThrownBy(() -> initializer.run(arguments))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("together");

        configure("", "password123");
        assertThatThrownBy(() -> initializer.run(arguments))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("together");

        configure("admin@example.com", "short");
        assertThatThrownBy(() -> initializer.run(arguments))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("8 to 72");
        verify(users, never()).save(any());
    }

    @Test
    void createsApprovedVerifiedAdminWithHashedEnvironmentPassword() {
        configure(" Admin@Example.COM ", "password123");
        when(users.findByEmail("admin@example.com")).thenReturn(Optional.empty());
        when(users.save(any())).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(UUID.randomUUID());
            return user;
        });

        initializer.run(arguments);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(users).save(captor.capture());
        User admin = captor.getValue();
        assertThat(admin.getEmail()).isEqualTo("admin@example.com");
        assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
        assertThat(admin.getAccountStatus()).isEqualTo(AccountStatus.APPROVED);
        assertThat(admin.isEmailVerified()).isTrue();
        assertThat(admin.getPassword()).isNotEqualTo("password123");
        assertThat(passwords.matches("password123", admin.getPassword())).isTrue();
    }

    @Test
    void promotesConfiguredExistingAccountAndUpdatesItsCredentials() {
        User existing = new User();
        existing.setId(UUID.randomUUID());
        existing.setFullName("Existing Owner");
        existing.setEmail("owner@example.com");
        existing.setPassword(passwords.encode("old-password"));
        existing.setRole(Role.TEACHER);
        existing.setAccountStatus(AccountStatus.REJECTED);
        existing.setRejectionReason("Previous registration decision");
        existing.setEmailVerified(false);
        existing.setVerificationOtp("123456");
        existing.setPasswordResetOtp("654321");
        existing.setPasswordResetExpiry(java.time.LocalDateTime.now().plusMinutes(10));
        configure("owner@example.com", "new-password");
        when(users.findByEmail("owner@example.com")).thenReturn(Optional.of(existing));
        when(users.save(existing)).thenReturn(existing);

        initializer.run(arguments);

        assertThat(existing.getRole()).isEqualTo(Role.ADMIN);
        assertThat(existing.getAccountStatus()).isEqualTo(AccountStatus.APPROVED);
        assertThat(existing.getRejectionReason()).isNull();
        assertThat(existing.isEmailVerified()).isTrue();
        assertThat(existing.getVerificationOtp()).isNull();
        assertThat(existing.getPasswordResetOtp()).isNull();
        assertThat(existing.getPasswordResetExpiry()).isNull();
        assertThat(existing.getFullName()).isEqualTo("Existing Owner");
        assertThat(passwords.matches("new-password", existing.getPassword())).isTrue();
        verify(users).save(existing);
    }
}
