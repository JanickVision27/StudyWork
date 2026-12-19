package com.studywork.service;

import com.studywork.dto.request.LoginRequest;
import com.studywork.dto.request.RegisterRequest;
import com.studywork.dto.request.UpdateProfileRequest;
import com.studywork.dto.response.AuthResponse;
import com.studywork.dto.response.UserResponse;
import com.studywork.dto.response.RegistrationResponse;
import com.studywork.entity.User;
import com.studywork.enums.AccountStatus;
import com.studywork.enums.Role;
import com.studywork.exception.AccountNotApprovedException;
import com.studywork.exception.BadRequestException;
import com.studywork.exception.DuplicateResourceException;
import com.studywork.exception.ResourceNotFoundException;
import com.studywork.exception.UnauthorizedException;
import com.studywork.exception.EmailNotVerifiedException;
import com.studywork.exception.ForbiddenException;
import com.studywork.dto.request.VerifyOtpRequest;
import com.studywork.dto.request.EmailRequest;
import com.studywork.repository.UserRepository;
import com.studywork.security.JwtService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Authentication and profile operations (STEP 9).
 *
 * <p>Full error handling (all through GlobalExceptionHandler mappings):</p>
 * <ul>
 *   <li>duplicate email → 409 (DuplicateException),</li>
 *   <li>bad credentials → 401 (UnauthorizedException),</li>
 *   <li>teacher registration without valid invitation code → 400
 *       (BadRequestException),</li>
 *   <li>invalid/missing role string → 400 (BadRequestException),</li>
 *   <li>unknown email on /me or /profile → 404 (NotFoundException).</li>
 * </ul>
 *
 * <p>Assumptions documented: role arrives as a String (see RegisterRequest —
 * enum JSON deserialization would 500 on unknown values, so validation happens
 * here); the teacher invitation code equals {@code TEACHER_INVITATION_CODE}
 * (env, default {@code TEACHER2026}) and is only required for TEACHER
 * registrations; passwords are BCrypt-hashed (72-byte bcrypt limit →
 * {@code @Size(max=72)}).</p>
 */
@Service
public class AuthService {
    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    /** Email shape accepted by the service layer (mirrors {@code @Email}). */
    private static final java.util.regex.Pattern EMAIL_PATTERN =
            java.util.regex.Pattern.compile(
                    "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final EmailService emailService;
    private final NotificationService notificationService;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    /** TEACHER_INVITATION_CODE env (see .env.example). */
    @Value("${app.teacher-invitation-code:TEACHER2026}")
    private String teacherInvitationCode;

    @Autowired
    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       AuthenticationManager authenticationManager,
                       EmailService emailService,
                       NotificationService notificationService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.authenticationManager = authenticationManager;
        this.emailService = emailService;
        this.notificationService = notificationService;
    }

    /**
     * Compatibility constructor for direct callers; registration alerts are
     * disabled when no NotificationService is supplied.
     */
    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       AuthenticationManager authenticationManager,
                       EmailService emailService) {
        this(userRepository, passwordEncoder, jwtService, authenticationManager,
                emailService, null);
    }

    /** Compatibility constructor for focused service tests. */
    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       JwtService jwtService, AuthenticationManager authenticationManager) {
        this(userRepository, passwordEncoder, jwtService, authenticationManager,
                new EmailService("", "", "StudyWork"));
    }

    /** POST /api/v1/auth/register */
    @Transactional
    public RegistrationResponse register(RegisterRequest request) {
        // STEP 20/21: defense in depth — the controller's Jakarta validation
        // (@Email, @Size) runs first on HTTP calls; these guards keep the
        // service correct when invoked directly (e.g. from unit tests).
        if (request.getName() == null || request.getName().isBlank()) {
            throw new BadRequestException("Name is required");
        }
        if (request.getEmail() == null
                || !EMAIL_PATTERN.matcher(request.getEmail().trim()).matches()) {
            throw new BadRequestException("Email must be valid");
        }
        if (request.getPassword() == null || request.getPassword().length() < 8
                || request.getPassword().length() > 72) {
            throw new BadRequestException("Password must be 8 to 72 characters");
        }

        String email = request.getEmail().trim().toLowerCase();
        Role role = parseRole(request.getRole());
        if (role == Role.TEACHER) {
            String provided = request.getInvitationCode();
            if (provided == null || !provided.trim().equals(teacherInvitationCode)) {
                throw new BadRequestException(
                        "A valid teacher invitation code is required for teacher registration");
            }
        }

        java.util.Optional<User> existing = userRepository.findByEmail(email);
        User user = existing.orElseGet(User::new);
        if (existing.isPresent() && user.isEmailVerified()) {
            throw new DuplicateResourceException("Email already registered");
        }
        user.setFullName(request.getName().trim());
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setRole(role);
        // Only a newly created account enters the approval queue. In particular,
        // re-registering a legacy unverified account must not remove its
        // grandfathered APPROVED status from the V23 migration.
        if (existing.isEmpty()) {
            user.setAccountStatus(AccountStatus.PENDING);
        }
        setNewOtp(user);
        userRepository.save(user);
        if (existing.isEmpty()) {
            notifyAdminsOfNewRegistration(user);
        }
        emailService.sendOtpEmail(email, user.getFullName(), user.getVerificationOtp());
        boolean requiresApproval = !user.isApproved();
        return new RegistrationResponse(
                requiresApproval
                        ? "Registration initiated. Verify your email, then wait for administrator approval."
                        : "Registration initiated. Please verify your email with the OTP sent.",
                email, true, requiresApproval);
    }

    /** POST /api/v1/auth/login */
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        return authenticate(request, null);
    }

    /**
     * POST /api/v1/auth/admin/login — authenticates the stored account and
     * issues a token only when that account's persisted role is ADMIN.
     */
    @Transactional(readOnly = true)
    public AuthResponse adminLogin(LoginRequest request) {
        return authenticate(request, Role.ADMIN);
    }

    private AuthResponse authenticate(LoginRequest request, Role requiredRole) {
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            request.getEmail().trim().toLowerCase(), request.getPassword()));
        } catch (BadCredentialsException ex) {
            throw new UnauthorizedException("Invalid email or password");
        }

        UserDetails userDetails = (UserDetails) authentication.getPrincipal();
        User user = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password"));

        if (requiredRole != null && user.getRole() != requiredRole) {
            throw new ForbiddenException("Administrator access required");
        }
        if (!user.isEmailVerified()) throw new EmailNotVerifiedException(user.getEmail());
        if (!user.isApproved()) {
            throw new AccountNotApprovedException(
                    user.getEmail(), user.getAccountStatus(), user.getRejectionReason());
        }
        return buildAuthResponse(user);
    }

    @Transactional
    public AuthResponse verifyOtp(VerifyOtpRequest request) {
        User user = userRepository.findByEmail(request.getEmail().trim().toLowerCase())
                .orElseThrow(() -> new BadRequestException("Invalid or expired OTP"));
        if (user.isEmailVerified() || user.getVerificationOtp() == null
                || !user.getVerificationOtp().equals(request.getOtp())
                || user.getOtpExpiryTime() == null || !user.getOtpExpiryTime().isAfter(LocalDateTime.now())) {
            throw new BadRequestException("Invalid or expired OTP");
        }
        user.setEmailVerified(true);
        user.setVerificationOtp(null);
        user.setOtpExpiryTime(null);
        User saved = userRepository.save(user);
        return saved.isApproved() ? buildAuthResponse(saved)
                : AuthResponse.awaitingApproval(UserResponse.from(saved));
    }

    @Transactional
    public void resendOtp(EmailRequest request) {
        userRepository.findByEmail(request.getEmail().trim().toLowerCase()).filter(u -> !u.isEmailVerified())
                .ifPresent(user -> {
                    setNewOtp(user);
                    userRepository.save(user);
                    emailService.sendOtpEmail(user.getEmail(), user.getFullName(), user.getVerificationOtp());
                });
    }

    /** Alert only verified, approved admins, and email only after commit. */
    private void notifyAdminsOfNewRegistration(User applicant) {
        // Legacy direct constructors retain their previous no-alert behavior.
        if (notificationService == null) return;
        List<User> admins = userRepository.findAllByRole(Role.ADMIN).stream()
                .filter(admin -> admin.isEmailVerified() && admin.isApproved())
                .toList();
        for (User admin : admins) {
            notificationService.notifyAdminNewRegistration(admin, applicant);
            EmailService.afterCommit(() -> emailService.sendNewRegistrationAdminEmail(
                    admin.getEmail(), admin.getFullName(), applicant.getFullName(),
                    applicant.getEmail(), applicant.getRole().name()));
        }
    }

    private void setNewOtp(User user) {
        user.setEmailVerified(false);
        user.setVerificationOtp(Integer.toString(100000 + SECURE_RANDOM.nextInt(900000)));
        user.setOtpExpiryTime(LocalDateTime.now().plusMinutes(10));
    }

    /**
     * POST /api/v1/auth/forgot-password — issues a 6-digit reset OTP.
     *
     * <p>Unknown address → 404 with the friendly message "No account found
     * with this email" (spec requirement). Known address → OTP + 10-minute
     * expiry saved on the user and the Brevo reset email sent asynchronously;
     * the response is always the same success message so the endpoint stays
     * fast.</p>
     */
    @Transactional
    public java.util.Map<String, String> forgotPassword(
            com.studywork.dto.request.ForgotPasswordRequest request) {
        String email = request.getEmail() == null ? ""
                : request.getEmail().trim().toLowerCase();
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No account found with this email"));

        user.setPasswordResetOtp(Integer.toString(
                100000 + SECURE_RANDOM.nextInt(900000)));
        user.setPasswordResetExpiry(LocalDateTime.now().plusMinutes(10));
        userRepository.save(user);
        emailService.sendPasswordResetOtpEmail(
                user.getEmail(), user.getFullName(), user.getPasswordResetOtp());
        return java.util.Map.of("message",
                "Password reset code sent to your email.");
    }

    /**
     * POST /api/v1/auth/reset-password — verifies the OTP, then re-hashes
     * the new password with the BCrypt {@code PasswordEncoder} and clears the
     * reset fields. Invalid/expired code → 400 "Invalid or expired reset code".
     */
    @Transactional
    public java.util.Map<String, String> resetPassword(
            com.studywork.dto.request.ResetPasswordRequest request) {
        String email = request.getEmail() == null ? ""
                : request.getEmail().trim().toLowerCase();
        String otp = request.getOtp() == null ? "" : request.getOtp().trim();
        if (request.getNewPassword() == null || request.getNewPassword().length() < 8
                || request.getNewPassword().length() > 72) {
            throw new BadRequestException("Password must be 8 to 72 characters");
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new BadRequestException(
                        "Invalid or expired reset code"));
        boolean otpMatches = user.getPasswordResetOtp() != null
                && user.getPasswordResetOtp().equals(otp);
        boolean notExpired = user.getPasswordResetExpiry() != null
                && LocalDateTime.now().isBefore(user.getPasswordResetExpiry());
        if (!otpMatches || !notExpired) {
            throw new BadRequestException("Invalid or expired reset code");
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        user.setPasswordResetOtp(null);
        user.setPasswordResetExpiry(null);
        userRepository.save(user);
        log.info("Password reset completed for user {}", user.getId());
        return java.util.Map.of("message",
                "Password has been successfully reset. Please log in with your new password.");
    }

    /** GET /api/v1/auth/me — resolves the principal from the token. */
    @Transactional(readOnly = true)
    public UserResponse getMe(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: email=" + email));
        return UserResponse.from(user);
    }

    /** PUT /api/v1/auth/profile — updates the name and returns the DTO. */
    @Transactional
    public UserResponse updateProfile(String email, UpdateProfileRequest request) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: email=" + email));

        if (request.getName() != null && !request.getName().isBlank()) {
            user.setFullName(request.getName().trim());
        }
        if (request.getPhoneNumber()!=null) user.setPhoneNumber(request.getPhoneNumber());
        if (request.getBio()!=null) user.setBio(request.getBio());
        if (request.isDateOfBirthProvided()) user.setDateOfBirth(request.parseDateOfBirth());
        if (request.getCollegeName()!=null) user.setCollegeName(request.getCollegeName());
        if (request.getDepartment()!=null) user.setDepartment(request.getDepartment());
        if (request.getRollNumber()!=null) user.setRollNumber(request.getRollNumber());
        if (request.getAcademicYear()!=null) user.setAcademicYear(request.getAcademicYear());
        if (request.getSemester()!=null) user.setSemester(request.getSemester());
        if (request.getSkills()!=null) user.setSkills(request.getSkills());
        if (request.getEmployeeId()!=null) user.setEmployeeId(request.getEmployeeId());
        if (request.getDesignation()!=null) user.setDesignation(request.getDesignation());
        if (request.getQualification()!=null) user.setQualification(request.getQualification());
        if (request.getSpecialization()!=null) user.setSpecialization(request.getSpecialization());
        if (request.isYearsOfExperienceProvided()) user.setYearsOfExperience(request.parseYearsOfExperience());
        if (request.getSubjectsTaught()!=null) user.setSubjectsTaught(request.getSubjectsTaught());
        try {
            return UserResponse.from(userRepository.save(user));
        } catch (RuntimeException ex) {
            log.error("Failed to update profile for authenticated user {}", email, ex);
            throw ex;
        }
    }

    private AuthResponse buildAuthResponse(User user) {
        if (!user.isApproved()) return AuthResponse.awaitingApproval(UserResponse.from(user));
        String token = jwtService.generateToken(user);
        long expiresInSeconds = jwtService.getExpirationMillis() / 1000;
        return new AuthResponse(token, expiresInSeconds, UserResponse.from(user));
    }

    /** Validates the role string; unknown values → 400 (clean JSON, no 500). */
    private Role parseRole(String rawRole) {
        if (rawRole == null || rawRole.isBlank()) {
            throw new BadRequestException("Role is required (STUDENT or TEACHER)");
        }
        try {
            Role role = Role.valueOf(rawRole.trim().toUpperCase());
            if (role == Role.ADMIN) throw new BadRequestException("Invalid role: must be STUDENT or TEACHER");
            return role;
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Invalid role: must be STUDENT or TEACHER");
        }
    }
}
