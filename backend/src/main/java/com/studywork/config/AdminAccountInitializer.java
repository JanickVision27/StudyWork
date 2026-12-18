package com.studywork.config;

import com.studywork.entity.User;
import com.studywork.enums.AccountStatus;
import com.studywork.enums.Role;
import com.studywork.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Creates or promotes the single bootstrap administrator from trusted environment
 * configuration. No administrator is created when both settings are absent.
 */
@Component
public class AdminAccountInitializer implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(AdminAccountInitializer.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.admin.email:}")
    private String adminEmail;

    @Value("${app.admin.password:}")
    private String adminPassword;

    @Value("${app.admin.name:Platform Administrator}")
    private String adminName;

    public AdminAccountInitializer(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String email = adminEmail == null ? "" : adminEmail.trim().toLowerCase(Locale.ROOT);
        String password = adminPassword == null ? "" : adminPassword;
        if (email.isEmpty() && password.isEmpty()) {
            log.info("No bootstrap administrator configured");
            return;
        }
        if (email.isEmpty() || password.isEmpty()) {
            throw new IllegalStateException("ADMIN_EMAIL and ADMIN_PASSWORD must be provided together");
        }
        if (password.length() < 8 || password.length() > 72) {
            throw new IllegalStateException("ADMIN_PASSWORD must be 8 to 72 characters");
        }

        User admin = userRepository.findByEmail(email).orElseGet(User::new);
        boolean created = admin.getId() == null;
        admin.setFullName(created || admin.getFullName() == null || admin.getFullName().isBlank()
                ? adminName : admin.getFullName());
        admin.setEmail(email);
        admin.setRole(Role.ADMIN);
        admin.setAccountStatus(AccountStatus.APPROVED);
        admin.setRejectionReason(null);
        admin.setEmailVerified(true);
        admin.setVerificationOtp(null);
        admin.setOtpExpiryTime(null);
        admin.setPasswordResetOtp(null);
        admin.setPasswordResetExpiry(null);
        if (created || !passwordEncoder.matches(password, admin.getPassword())) {
            admin.setPassword(passwordEncoder.encode(password));
        }
        userRepository.save(admin);
        log.info("Bootstrap administrator is ready: {}", email);
    }
}
