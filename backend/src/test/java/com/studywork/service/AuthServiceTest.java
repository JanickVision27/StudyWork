package com.studywork.service;

import com.studywork.dto.request.RegisterRequest;
import com.studywork.dto.response.AuthResponse;
import com.studywork.dto.response.RegistrationResponse;
import com.studywork.entity.User;
import com.studywork.enums.Role;
import com.studywork.exception.BadRequestException;
import com.studywork.exception.DuplicateResourceException;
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

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * STEP 21 — unit tests for {@link AuthService} business logic.
 * Pure Mockito: no database, no Spring context, no external services.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private JwtService jwtService;
    @Mock
    private AuthenticationManager authenticationManager;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private AuthService service;

    @BeforeEach
    void setUp() {
        service = new AuthService(userRepository, passwordEncoder, jwtService,
                authenticationManager);
        // @Value-injected field — set directly for the unit test.
        ReflectionTestUtils.setField(service, "teacherInvitationCode", "TEST-CODE");
        when(jwtService.generateToken(any())).thenReturn("jwt-token");
        when(jwtService.getExpirationMillis()).thenReturn(3_600_000L);
        when(userRepository.save(any())).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            if (u.getId() == null) {
                u.setId(UUID.randomUUID());
            }
            return u;
        });
    }

    private RegisterRequest request(String name, String email, String password,
                                    String role, String code) {
        RegisterRequest r = new RegisterRequest();
        r.setName(name);
        r.setEmail(email);
        r.setPassword(password);
        r.setRole(role);
        r.setInvitationCode(code);
        return r;
    }

    // ------------------------------------------------------------------
    // Registration
    // ------------------------------------------------------------------

    @Test
    void successfulRegistrationRequiresVerificationAndSavesUser() {
        when(userRepository.existsByEmail("new@study.test")).thenReturn(false);

        RegisterRequest registrationRequest = request(
                "New User", "new@study.test", "password123", "STUDENT", null);
        RegistrationResponse response = service.register(registrationRequest);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        User saved = captor.getValue();
        assertThat(saved.getEmail()).isEqualTo("new@study.test"); // normalized
        assertThat(saved.getFullName()).isEqualTo("New User");
        assertThat(saved.getRole()).isEqualTo(Role.STUDENT);
        assertThat(response.isRequiresVerification()).isTrue();
        assertThat(response.getEmail()).isEqualTo(registrationRequest.getEmail());
    }

    @Test
    void duplicateEmailIsRejected() {
        when(userRepository.existsByEmail("dup@study.test")).thenReturn(true);

        assertThatThrownBy(() -> service.register(request(
                "D", "dup@study.test", "password123", "STUDENT", null)))
                .isInstanceOf(DuplicateResourceException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void invalidEmailFormatIsRejected() {
        assertThatThrownBy(() -> service.register(request(
                "X", "not-an-email", "password123", "STUDENT", null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Email");
        verify(userRepository, never()).save(any());
    }

    @Test
    void weakPasswordIsRejected() {
        assertThatThrownBy(() -> service.register(request(
                "X", "ok@study.test", "short", "STUDENT", null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Password");
        verify(userRepository, never()).save(any());
    }

    @Test
    void passwordIsStoredHashedNotPlaintext() {
        when(userRepository.existsByEmail("hash@study.test")).thenReturn(false);

        service.register(request(
                "H", "hash@study.test", "password123", "STUDENT", null));

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        String stored = captor.getValue().getPassword();
        assertThat(stored).isNotEqualTo("password123");
        assertThat(stored).startsWith("$2"); // bcrypt prefix
        assertThat(passwordEncoder.matches("password123", stored)).isTrue();
    }

    @Test
    void teacherWithoutInvitationCodeIsRejected() {
        assertThatThrownBy(() -> service.register(request(
                "T", "t@study.test", "password123", "TEACHER", null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("invitation code");
        assertThatThrownBy(() -> service.register(request(
                "T", "t@study.test", "password123", "TEACHER", "WRONG-CODE")))
                .isInstanceOf(BadRequestException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void teacherWithValidInvitationCodeIsAccepted() {
        when(userRepository.existsByEmail("t@study.test")).thenReturn(false);

        RegisterRequest registrationRequest = request(
                "T", "t@study.test", "password123", "TEACHER", "TEST-CODE");
        RegistrationResponse response = service.register(registrationRequest);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().getRole()).isEqualTo(Role.TEACHER);
        assertThat(response.isRequiresVerification()).isTrue();
        assertThat(response.getEmail()).isEqualTo(registrationRequest.getEmail());
    }

    // ------------------------------------------------------------------
    // Login
    // ------------------------------------------------------------------

    @Test
    void successfulLoginReturnsToken() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail("me@study.test");
        user.setFullName("Me");
        user.setRole(Role.STUDENT);

        UserDetails principal = org.springframework.security.core.userdetails.User
                .withUsername("me@study.test").password("x").roles("STUDENT").build();
        Authentication auth = new UsernamePasswordAuthenticationToken(
                principal, null, principal.getAuthorities());
        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(userRepository.findByEmail("me@study.test")).thenReturn(Optional.of(user));

        AuthResponse response = service.login(login("me@study.test", "password123"));

        assertThat(response.getToken()).isEqualTo("jwt-token");
        assertThat(response.getUser().getEmail()).isEqualTo("me@study.test");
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

    private com.studywork.dto.request.LoginRequest login(String email, String pw) {
        com.studywork.dto.request.LoginRequest r =
                new com.studywork.dto.request.LoginRequest();
        r.setEmail(email);
        r.setPassword(pw);
        return r;
    }
}
