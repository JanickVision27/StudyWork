package com.studywork.service;

import com.studywork.dto.request.LoginRequest;
import com.studywork.dto.request.RegisterRequest;
import com.studywork.dto.request.VerifyOtpRequest;
import com.studywork.dto.response.AuthResponse;
import com.studywork.dto.response.RegistrationResponse;
import com.studywork.entity.User;
import com.studywork.enums.AccountStatus;
import com.studywork.enums.Role;
import com.studywork.exception.AccountNotApprovedException;
import com.studywork.exception.BadRequestException;
import com.studywork.exception.DuplicateResourceException;
import com.studywork.exception.EmailNotVerifiedException;
import com.studywork.exception.UnauthorizedException;
import com.studywork.repository.UserRepository;
import com.studywork.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Unit tests for registration, email verification and approval-aware login. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private JwtService jwtService;
    @Mock private AuthenticationManager authenticationManager;
    @Mock private EmailService emailService;
    @Mock private NotificationService notificationService;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private AuthService service;

    @BeforeEach
    void setUp() {
        service = new AuthService(userRepository, passwordEncoder, jwtService,
                authenticationManager, emailService, notificationService);
        ReflectionTestUtils.setField(service, "teacherInvitationCode", "TEST-CODE");
        when(jwtService.generateToken(any())).thenReturn("jwt-token");
        when(jwtService.getExpirationMillis()).thenReturn(3_600_000L);
        when(userRepository.findAllByRole(Role.ADMIN)).thenReturn(List.of());
        when(userRepository.save(any())).thenAnswer(inv -> {
            User user = inv.getArgument(0);
            if (user.getId() == null) user.setId(UUID.randomUUID());
            return user;
        });
    }

    private RegisterRequest request(String name, String email, String password,
                                    String role, String code) {
        RegisterRequest request = new RegisterRequest();
        request.setName(name);
        request.setEmail(email);
        request.setPassword(password);
        request.setRole(role);
        request.setInvitationCode(code);
        return request;
    }

    private LoginRequest login(String email, String password) {
        LoginRequest request = new LoginRequest();
        request.setEmail(email);
        request.setPassword(password);
        return request;
    }

    private User user(String email, Role role, AccountStatus status, boolean verified) {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail(email);
        user.setFullName("Test User");
        user.setPassword(passwordEncoder.encode("password123"));
        user.setRole(role);
        user.setAccountStatus(status);
        user.setEmailVerified(verified);
        return user;
    }

    private void authenticate(String email) {
        UserDetails principal = org.springframework.security.core.userdetails.User
                .withUsername(email).password("x").roles("STUDENT").build();
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                principal, null, principal.getAuthorities());
        when(authenticationManager.authenticate(any())).thenReturn(authentication);
    }

    @Test
    void newRegistrationIsPendingAndDoesNotIssueToken() {
        when(userRepository.findByEmail("new@study.test")).thenReturn(Optional.empty());

        RegistrationResponse response = service.register(request(
                "New User", "new@study.test", "password123", "STUDENT", null));

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        User saved = captor.getValue();
        assertThat(saved.getEmail()).isEqualTo("new@study.test");
        assertThat(saved.getFullName()).isEqualTo("New User");
        assertThat(saved.getRole()).isEqualTo(Role.STUDENT);
        assertThat(saved.getAccountStatus()).isEqualTo(AccountStatus.PENDING);
        assertThat(saved.isEmailVerified()).isFalse();
        assertThat(response.isRequiresVerification()).isTrue();
        assertThat(response.isRequiresApproval()).isTrue();
        assertThat(response.getEmail()).isEqualTo("new@study.test");
        verify(emailService).sendOtpEmail(eq("new@study.test"), eq("New User"), anyString());
        verify(jwtService, never()).generateToken(any());
    }

    @Test
    void firstRegistrationNotifiesOnlyEligibleAdmins() {
        when(userRepository.findByEmail("new@study.test")).thenReturn(Optional.empty());
        User admin = user("admin@study.test", Role.ADMIN, AccountStatus.APPROVED, true);
        admin.setFullName("Platform Admin");
        User unverified = user("unverified@study.test", Role.ADMIN, AccountStatus.APPROVED, false);
        User pending = user("pending@study.test", Role.ADMIN, AccountStatus.PENDING, true);
        when(userRepository.findAllByRole(Role.ADMIN))
                .thenReturn(List.of(admin, unverified, pending));

        service.register(request(
                "New User", "new@study.test", "password123", "STUDENT", null));

        verify(notificationService).notifyAdminNewRegistration(eq(admin), any(User.class));
        verify(notificationService, never()).notifyAdminNewRegistration(eq(unverified), any(User.class));
        verify(notificationService, never()).notifyAdminNewRegistration(eq(pending), any(User.class));
        verify(emailService).sendNewRegistrationAdminEmail(
                "admin@study.test", "Platform Admin", "New User", "new@study.test", "STUDENT");
        verify(emailService, never()).sendNewRegistrationAdminEmail(
                eq("unverified@study.test"), anyString(), anyString(), anyString(), anyString());
        verify(emailService, never()).sendNewRegistrationAdminEmail(
                eq("pending@study.test"), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void adminEmailWaitsForRegistrationCommit() {
        when(userRepository.findByEmail("commit@study.test")).thenReturn(Optional.empty());
        User admin = user("admin@study.test", Role.ADMIN, AccountStatus.APPROVED, true);
        when(userRepository.findAllByRole(Role.ADMIN)).thenReturn(List.of(admin));
        TransactionSynchronizationManager.initSynchronization();
        try {
            service.register(request(
                    "Commit User", "commit@study.test", "password123", "STUDENT", null));

            verify(emailService, never()).sendNewRegistrationAdminEmail(
                    anyString(), anyString(), anyString(), anyString(), anyString());
            for (TransactionSynchronization synchronization
                    : TransactionSynchronizationManager.getSynchronizations()) {
                synchronization.afterCommit();
            }
            verify(emailService).sendNewRegistrationAdminEmail(
                    eq(admin.getEmail()), eq(admin.getFullName()), eq("Commit User"),
                    eq("commit@study.test"), eq("STUDENT"));
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void existingUnverifiedRegistrationDoesNotNotifyAdminsAgain() {
        User existing = user("pending@study.test", Role.STUDENT, AccountStatus.PENDING, false);
        when(userRepository.findByEmail(existing.getEmail())).thenReturn(Optional.of(existing));

        service.register(request(
                "Updated Name", existing.getEmail(), "password123", "STUDENT", null));

        verifyNoInteractions(notificationService);
        verify(emailService, never()).sendNewRegistrationAdminEmail(
                anyString(), anyString(), anyString(), anyString(), anyString());
        verify(emailService).sendOtpEmail(
                eq(existing.getEmail()), eq("Updated Name"), anyString());
    }

    @Test
    void duplicateVerifiedEmailIsRejected() {
        User existing = user("dup@study.test", Role.STUDENT, AccountStatus.APPROVED, true);
        when(userRepository.findByEmail("dup@study.test")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.register(request(
                "D", "dup@study.test", "password123", "STUDENT", null)))
                .isInstanceOf(DuplicateResourceException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void legacyUnverifiedRegistrationKeepsGrandfatheredApproval() {
        User existing = user("legacy@study.test", Role.STUDENT, AccountStatus.APPROVED, false);
        when(userRepository.findByEmail("legacy@study.test")).thenReturn(Optional.of(existing));

        RegistrationResponse response = service.register(request(
                "Legacy", "legacy@study.test", "password123", "STUDENT", null));

        assertThat(existing.getAccountStatus()).isEqualTo(AccountStatus.APPROVED);
        assertThat(response.isRequiresApproval()).isFalse();
    }

    @Test
    void publicRegistrationCannotCreateAdmin() {
        assertThatThrownBy(() -> service.register(request(
                "A", "admin@study.test", "password123", "ADMIN", null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("STUDENT or TEACHER");
        verify(userRepository, never()).save(any());
    }

    @Test
    void invalidRegistrationInputIsRejected() {
        assertThatThrownBy(() -> service.register(request(
                "X", "not-an-email", "password123", "STUDENT", null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Email");
        assertThatThrownBy(() -> service.register(request(
                "X", "ok@study.test", "short", "STUDENT", null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Password");
        verify(userRepository, never()).save(any());
    }

    @Test
    void passwordIsStoredHashedNotPlaintext() {
        when(userRepository.findByEmail("hash@study.test")).thenReturn(Optional.empty());

        service.register(request("H", "hash@study.test", "password123", "STUDENT", null));

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        String stored = captor.getValue().getPassword();
        assertThat(stored).isNotEqualTo("password123").startsWith("$2");
        assertThat(passwordEncoder.matches("password123", stored)).isTrue();
    }

    @Test
    void teacherInvitationCodeRemainsRequired() {
        assertThatThrownBy(() -> service.register(request(
                "T", "t@study.test", "password123", "TEACHER", null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("invitation code");
        assertThatThrownBy(() -> service.register(request(
                "T", "t@study.test", "password123", "TEACHER", "WRONG-CODE")))
                .isInstanceOf(BadRequestException.class);
        verify(userRepository, never()).save(any());

        when(userRepository.findByEmail("t@study.test")).thenReturn(Optional.empty());
        RegistrationResponse response = service.register(request(
                "T", "t@study.test", "password123", "TEACHER", "TEST-CODE"));
        assertThat(response.isRequiresVerification()).isTrue();
        assertThat(response.isRequiresApproval()).isTrue();
    }

    @Test
    void approvedVerifiedLoginReturnsToken() {
        User user = user("me@study.test", Role.STUDENT, AccountStatus.APPROVED, true);
        authenticate(user.getEmail());
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));

        AuthResponse response = service.login(login(user.getEmail(), "password123"));

        assertThat(response.getToken()).isEqualTo("jwt-token");
        assertThat(response.getTokenType()).isEqualTo("Bearer");
        assertThat(response.getExpiresIn()).isEqualTo(3600);
        assertThat(response.isRequiresApproval()).isFalse();
        assertThat(response.getUser().getEmail()).isEqualTo(user.getEmail());
        assertThat(response.getUser().getAccountStatus()).isEqualTo("APPROVED");
    }

    @Test
    void pendingAndRejectedLoginsAreBlockedWithoutToken() {
        for (AccountStatus status : new AccountStatus[]{AccountStatus.PENDING, AccountStatus.REJECTED}) {
            String email = status.name().toLowerCase() + "@study.test";
            User user = user(email, Role.STUDENT, status, true);
            authenticate(email);
            when(userRepository.findByEmail(email)).thenReturn(Optional.of(user));

            assertThatThrownBy(() -> service.login(login(email, "password123")))
                    .isInstanceOf(AccountNotApprovedException.class)
                    .satisfies(error -> assertThat(
                            ((AccountNotApprovedException) error).getAccountStatus()).isEqualTo(status));
        }
        verify(jwtService, never()).generateToken(any());
    }

    @Test
    void unverifiedLoginIsBlockedBeforeApprovalCheck() {
        User user = user("new@study.test", Role.STUDENT, AccountStatus.PENDING, false);
        authenticate(user.getEmail());
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.login(login(user.getEmail(), "password123")))
                .isInstanceOf(EmailNotVerifiedException.class);
        verify(jwtService, never()).generateToken(any());
    }

    @Test
    void invalidPasswordIsRejectedWith401StyleError() {
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("bad"));

        assertThatThrownBy(() -> service.login(login("me@study.test", "wrong-pass")))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("Invalid email or password");
        verify(userRepository, never()).findByEmail(anyString());
    }

    @Test
    void otpVerificationMarksEmailVerifiedButPendingAccountReceivesNoToken() {
        User user = user("pending@study.test", Role.STUDENT, AccountStatus.PENDING, false);
        user.setVerificationOtp("123456");
        user.setOtpExpiryTime(LocalDateTime.now().plusMinutes(5));
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        VerifyOtpRequest request = new VerifyOtpRequest();
        request.setEmail(user.getEmail());
        request.setOtp("123456");

        AuthResponse response = service.verifyOtp(request);

        assertThat(user.isEmailVerified()).isTrue();
        assertThat(user.getVerificationOtp()).isNull();
        assertThat(response.getToken()).isNull();
        assertThat(response.getTokenType()).isNull();
        assertThat(response.isRequiresApproval()).isTrue();
        assertThat(response.getUser().getAccountStatus()).isEqualTo("PENDING");
        verify(jwtService, never()).generateToken(any());
    }

    @Test
    void otpVerificationOfGrandfatheredAccountStillReturnsToken() {
        User user = user("legacy@study.test", Role.STUDENT, AccountStatus.APPROVED, false);
        user.setVerificationOtp("123456");
        user.setOtpExpiryTime(LocalDateTime.now().plusMinutes(5));
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        VerifyOtpRequest request = new VerifyOtpRequest();
        request.setEmail(user.getEmail());
        request.setOtp("123456");

        AuthResponse response = service.verifyOtp(request);

        assertThat(response.getToken()).isEqualTo("jwt-token");
        assertThat(response.isRequiresApproval()).isFalse();
    }
}
